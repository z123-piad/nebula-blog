package com.nebula.blog.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nebula.blog.user.User;
import com.nebula.blog.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * 飞书 OAuth 登录业务逻辑。
 *
 * <h3>整体流程</h3>
 *
 * <pre>
 * 1. 前端跳转飞书授权页（带 state 防 CSRF）
 * 2. 用户扫码同意 → 飞书 302 回调到我们后端，带 code + state
 * 3. 后端校验 state（防 CSRF）
 * 4. 用 code 换 user_access_token
 * 5. 用 token 调 /user_info 拿到飞书 user_id、姓名、头像
 * 6. 按飞书 user_id 查本地用户：
 *      有 → 直接登录
 *      没有 → 自动注册（绑定到新建的本地账号）
 * 7. 签发我们自己的 JWT
 * </pre>
 *
 * <h3>关键决策</h3>
 *
 * <ul>
 *   <li><b>用飞书 user_id 做关联键，不用手机号/邮箱</b> ——
 *       手机号会变、邮箱可能没权限拿，user_id 是飞书侧唯一且稳定的标识</li>
 *   <li><b>本地密码字段可空</b> ——
 *       飞书登录创建的账号没有密码，User 实体的 passwordHash 改为可空</li>
 *   <li><b>state 存内存 Map 而不是 Redis</b> ——
 *       博客单实例，state 5 分钟过期，量级用不着 Redis</li>
 *   <li><b>自动注册的用户名生成规则</b> ——
 *       {@code feishu_} + 飞书 user_id 后 8 位，避免和已有用户名冲突</li>
 * </ul>
 *
 * <h3>安全</h3>
 *
 * <ul>
 *   <li>state 一次性使用，用过即删 —— 防重放</li>
 *   <li>state 5 分钟过期 —— 防长期有效的 CSRF token</li>
 *   <li>App Secret 只在服务端，从不下发前端</li>
 *   <li>飞书返回的 code 只能用一次，我们只调一次接口</li>
 * </ul>
 *
 * @author nebula
 */
@Service
public class FeishuAuthService {

    private static final Logger log = LoggerFactory.getLogger(FeishuAuthService.class);

    /** state 有效期：5 分钟。足够用户扫码，又不会长期有效 */
    private static final long STATE_TTL_MS = 5 * 60 * 1000L;

    private final FeishuProperties props;
    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final JwtTokenProvider tokenProvider;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    /**
     * state 存储：state → 过期时间戳。
     *
     * <p>用 ConcurrentHashMap 而不是普通 HashMap ——
     * 回调可能并发到达（用户刷新页面），必须线程安全。
     *
     * <p>为什么不用 Database：state 是短生命周期的一次性凭证，
     * 存数据库反而引入「谁来清理过期记录」的问题。
     * 内存 Map 配合过期判断，重启丢失可接受（用户重试即可）。
     */
    private final java.util.concurrent.ConcurrentHashMap<String, Long> stateStore =
            new java.util.concurrent.ConcurrentHashMap<>();

    public FeishuAuthService(FeishuProperties props,
                             UserRepository userRepository,
                             PasswordHasher passwordHasher,
                             JwtTokenProvider tokenProvider,
                             ObjectMapper objectMapper) {
        this.props = props;
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.tokenProvider = tokenProvider;
        this.objectMapper = objectMapper;
        // RestClient 不需要连接池配置 —— 飞书接口调用频率很低
        this.restClient = RestClient.create();
    }

    /**
     * 生成授权 URL，同时把 state 存起来。
     *
     * <p>state 是随机字符串，回调时校验它 —— 没有它，
     * 攻击者可以构造一个 code 发给受害者，让受害者用自己的飞书账号
     * 登录攻击者的账号（登录 CSRF）。
     *
     * @param redirectUri 动态回调地址（按请求推导，支持多环境访问）
     * @return 完整的飞书授权页 URL
     */
    public String buildAuthorizeUrl(String redirectUri) {
        String state = randomState();
        stateStore.put(state, System.currentTimeMillis() + STATE_TTL_MS);
        pruneExpired();

        return props.getAuthorizeUrl()
                + "?app_id=" + urlEncode(props.getAppId())
                + "&redirect_uri=" + urlEncode(redirectUri)
                + "&state=" + urlEncode(state);
    }

    /**
     * 用回调 code 换 JWT。
     *
     * <p>流程见类注释。每一步失败都抛 {@link FeishuAuthException}，
     * 带上合适的 HTTP 状态码，Controller 映射给前端。
     *
     * @param code        飞书回调带来的授权码
     * @param state       飞书回调带来的 state，必须和我们发出的一致
     * @param redirectUri 动态回调地址（换 token 时要传同样的值，飞书会校验一致性）
     * @return 登录结果（JWT + 用户信息）
     * @throws FeishuAuthException code/state 无效、飞书接口失败等
     */
    @Transactional
    public AuthResponse loginWithCode(String code, String state, String redirectUri) {
        // 1. 校验 state —— 防 CSRF，且必须是一次性的
        if (state == null || state.isBlank()) {
            throw new FeishuAuthException("缺少 state 参数", 400);
        }
        Long expireAt = stateStore.remove(state);
        if (expireAt == null) {
            // state 不存在：要么被用过（重放），要么不是我们发的
            throw new FeishuAuthException("state 无效或已使用，请重新登录", 400);
        }
        if (System.currentTimeMillis() > expireAt) {
            throw new FeishuAuthException("state 已过期，请重新登录", 400);
        }

        if (code == null || code.isBlank()) {
            throw new FeishuAuthException("缺少 code 参数", 400);
        }

        // 2. code 换 user_access_token
        JsonNode tokenResp = postForm(props.getAccessTokenUrl(), form()
                .add("grant_type", "authorization_code")
                .add("client_id", props.getAppId())
                .add("client_secret", props.getAppSecret())
                .add("code", code)
                .add("redirect_uri", redirectUri)
                .build());

        String accessToken = text(tokenResp, "access_token");
        if (accessToken == null || accessToken.isBlank()) {
            String errMsg = text(tokenResp, "error_description");
            log.warn("飞书换 token 失败: {}", errMsg != null ? errMsg : tokenResp);
            throw new FeishuAuthException(
                    "飞书授权失败：" + (errMsg != null ? errMsg : "无法获取访问令牌"), 502);
        }

        // 3. 调 user_info 拿用户身份
        JsonNode userResp = getJson(props.getUserInfoUrl(), accessToken);
        // 飞书返回 {"code":0,"data":{...}}，用户字段在 data 里；兼容平铺返回
        JsonNode userInfo = userResp.get("data") != null && userResp.get("data").isObject()
                ? userResp.get("data") : userResp;
        String feishuUserId = text(userInfo, "user_id");
        if (feishuUserId == null || feishuUserId.isBlank()) {
            // v1 user_info 只返回 open_id；user_id 要走 contact 接口才有
            feishuUserId = text(userInfo, "open_id");
        }
        if (feishuUserId == null || feishuUserId.isBlank()) {
            log.warn("飞书 user_info 未返回 user_id/open_id: {}", userResp);
            throw new FeishuAuthException("无法获取飞书用户身份", 502);
        }

        String name = text(userInfo, "name");
        String avatar = text(userInfo, "avatar_url");
        String email = text(userInfo, "email");

        // 4. 查/建本地用户
        User user = findOrCreateUser(feishuUserId, name, avatar, email);

        // 5. 签发我们自己的 JWT
        String jwt = tokenProvider.generateToken(
                user.getId(), user.getUsername(), user.getRole().name());

        return new AuthResponse(jwt, UserResponse.from(user));
    }

    /**
     * 按飞书 user_id 查本地用户，没有就自动注册。
     *
     * <p>关联键是 {@code feishuUserId}，存在 User 实体的新字段里。
     *
     * <p><b>为什么不复用 username</b>：username 是用户自己起的登录名，
     * 飞书登录用户不需要知道这回事；而且飞书 user_id 格式固定
     * （如 {@code ou_xxxx}），直接当 username 既丑又可能和用户自起的冲突。
     *
     * <p><b>为什么密码哈希可以为 null</b>：飞书登录创建的账号
     * 永远不会走密码登录，passwordHash 用占位值即可。
     * 用固定占位值而不是 null，是因为实体字段原本 NOT NULL，
     * 改成可空要动数据库；占位值以 {@code feishu:} 开头，
     * PasswordHasher.matches 永远不会匹配成功（BCrypt 格式不符）。
     */
    private User findOrCreateUser(String feishuUserId, String name, String avatar, String email) {
        var existing = userRepository.findByFeishuUserId(feishuUserId);
        if (existing.isPresent()) {
            User u = existing.get();
            // 禁用用户不能登录（和密码登录同一套规则）
            if (!u.isEnabled()) {
                throw new FeishuAuthException("账号已被禁用，请联系管理员", 403);
            }
            // 顺手更新显示名（用户可能在飞书改了名字）
            if (name != null && !name.isBlank() && !name.equals(u.getDisplayName())) {
                u.setDisplayName(name);
            }
            return userRepository.save(u);
        }

        // 新用户：生成不冲突的用户名
        String username = generateUsername(feishuUserId);
        String hash = "feishu:" + feishuUserId;  // 占位，永远无法通过密码校验

        User user = new User(username, hash, name != null && !name.isBlank() ? name : username);
        user.setFeishuUserId(feishuUserId);
        user.setAvatarUrl(avatar);
        if (email != null && !email.isBlank()) {
            user.setEmail(email);
        }
        // 第一个用户自动成为管理员（和注册接口同一套规则）
        if (userRepository.count() == 0) {
            user.setRole(User.Role.ADMIN);
        }
        User saved = userRepository.save(user);
        log.info("飞书登录自动注册新用户: id={}, username={}, feishuUserId={}",
                saved.getId(), username, feishuUserId);
        return saved;
    }

    /**
     * 生成不和现有用户名冲突的用户名。
     *
     * <p>规则：{@code feishu_} + user_id 去掉前缀后的后 8 位。
     * user_id 形如 {@code ou_abc123def456}，取 {@code f123def4}。
     *
     * <p>如果撞了（概率极低），追加递增数字。
     */
    private String generateUsername(String feishuUserId) {
        String suffix = feishuUserId.replaceAll("[^a-zA-Z0-9]", "");
        if (suffix.length() > 8) suffix = suffix.substring(suffix.length() - 8);
        String base = "feishu_" + suffix;
        String candidate = base;
        int i = 1;
        while (userRepository.existsByUsername(candidate)) {
            candidate = base + "_" + (i++);
        }
        return candidate;
    }

    // ---- HTTP 辅助 ----

    private JsonNode postForm(String url, MultiValueMap<String, String> form) {
        try {
            String body = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class);
            return objectMapper.readTree(body != null ? body : "{}");
        } catch (Exception e) {
            log.error("飞书接口调用失败: {}", url, e);
            throw new FeishuAuthException("无法连接飞书服务", 502, e);
        }
    }

    private JsonNode getJson(String url, String bearerToken) {
        try {
            String body = restClient.get()
                    .uri(url)
                    .header("Authorization", "Bearer " + bearerToken)
                    .retrieve()
                    .body(String.class);
            return objectMapper.readTree(body != null ? body : "{}");
        } catch (Exception e) {
            log.error("飞书接口调用失败: {}", url, e);
            throw new FeishuAuthException("无法获取飞书用户信息", 502, e);
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    private static FormBuilder form() {
        return new FormBuilder();
    }

    /** 简单的表单参数构建器，避免直接 new LinkedMultiValueMap 的样板 */
    private static class FormBuilder {
        private final org.springframework.util.LinkedMultiValueMap<String, String> map =
                new org.springframework.util.LinkedMultiValueMap<>();

        FormBuilder add(String key, String value) {
            map.add(key, value);
            return this;
        }

        org.springframework.util.MultiValueMap<String, String> build() {
            return map;
        }
    }

    /** 生成随机 state（32 字节 hex） */
    private static String randomState() {
        byte[] bytes = new byte[32];
        new java.security.SecureRandom().nextBytes(bytes);
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    /** URL 编码，UTF-8 */
    private static String urlEncode(String s) {
        try {
            return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** 清理过期的 state，防止 Map 无限增长 */
    private void pruneExpired() {
        long now = System.currentTimeMillis();
        stateStore.entrySet().removeIf(e -> e.getValue() < now);
    }
}
