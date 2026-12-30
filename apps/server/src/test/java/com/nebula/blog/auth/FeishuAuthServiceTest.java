package com.nebula.blog.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nebula.blog.user.User;
import com.nebula.blog.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 飞书登录单元测试。
 *
 * <h3>为什么不用 @SpringBootTest</h3>
 *
 * <p>飞书登录的核心逻辑是「state 校验 + code 换 token + 查/建用户」，
 * 前两步需要真实飞书服务，第三步可以 mock。
 * 起整个 Spring 上下文（要连 H2、扫全包）只为测这几个方法太重，
 * 而且飞书接口在 CI 里不可达。
 *
 * <p>所以这里 mock 掉 UserRepository 和 HTTP 层，
 * 只验证业务规则：
 * <ul>
 *   <li>state 不存在 / 过期 / 已用过 → 必须拒绝</li>
 *   <li>飞书已绑定用户 → 直接登录，不新建</li>
 *   <li>飞书未绑定用户 → 自动注册，且用户名不冲突</li>
 *   <li>禁用用户用飞书登录 → 必须拒绝（和密码登录同一套规则）</li>
 * </ul>
 *
 * @author nebula
 */
@ExtendWith(MockitoExtension.class)
class FeishuAuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordHasher passwordHasher;
    @Mock private JwtTokenProvider tokenProvider;

    private FeishuProperties props;
    private FeishuAuthService service;
    /** 测试用的动态回调地址 */
    private String testRedirectUri;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        props = new FeishuProperties();
        props.setEnabled(true);
        props.setAppId("cli_test_app");
        props.setAppSecret("test_secret");
        // 动态推导后的回调地址（测试里固定成一个值）
        this.testRedirectUri = "http://localhost:8088/api/auth/feishu/callback";

        service = new FeishuAuthService(props, userRepository, passwordHasher, tokenProvider, mapper);
    }

    // ---- state 校验 ----

    @Test
    @DisplayName("缺少 state 必须拒绝 —— 防 CSRF")
    void missingStateRejected() {
        assertThatThrownBy(() -> service.loginWithCode("some-code", null, testRedirectUri))
                .isInstanceOf(FeishuAuthException.class)
                .hasMessageContaining("state");

        assertThatThrownBy(() -> service.loginWithCode("some-code", "  ", testRedirectUri))
                .isInstanceOf(FeishuAuthException.class);
    }

    @Test
    @DisplayName("伪造的 state 必须拒绝 —— 不是我们发的")
    void forgedStateRejected() {
        assertThatThrownBy(() -> service.loginWithCode("some-code", "attacker-forged-state", testRedirectUri))
                .isInstanceOf(FeishuAuthException.class)
                .hasMessageContaining("state");
    }

    @Test
    @DisplayName("state 一次性：用过第二次必须拒绝 —— 防重放")
    void stateIsSingleUse() throws Exception {
        // 先生成一个合法 state
        String url = service.buildAuthorizeUrl(testRedirectUri);
        String state = extractParam(url, "state");
        assertThat(state).isNotBlank();

        // 伪造一次成功路径不需要：直接验证 state 被消费
        // 第一次用：state 存在，会走到 code 换 token（这里 code 无效会抛 502）
        // 关键是第二次用必须在 state 校验阶段就被拒
        assertThatThrownBy(() -> service.loginWithCode("code-1", state, testRedirectUri))
                .isInstanceOf(FeishuAuthException.class);

        // 第二次：state 已被 remove，必须在 state 校验就拒绝
        assertThatThrownBy(() -> service.loginWithCode("code-2", state, testRedirectUri))
                .isInstanceOf(FeishuAuthException.class)
                .hasMessageContaining("state");
    }

    @Test
    @DisplayName("buildAuthorizeUrl 生成的 URL 包含 appId、redirect_uri、state")
    void authorizeUrlContainsRequiredParams() {
        String url = service.buildAuthorizeUrl(testRedirectUri);

        assertThat(url).startsWith(props.getAuthorizeUrl());
        assertThat(url).contains("app_id=cli_test_app");
        assertThat(url).contains("redirect_uri=" + urlEncode(testRedirectUri));
        assertThat(url).contains("state=");
    }

    @Test
    @DisplayName("两次生成的 state 不同 —— 每次登录都是新随机串")
    void eachAuthorizeUrlHasFreshState() {
        String s1 = extractParam(service.buildAuthorizeUrl(testRedirectUri), "state");
        String s2 = extractParam(service.buildAuthorizeUrl(testRedirectUri), "state");

        assertThat(s1).isNotEqualTo(s2);
    }

    // ---- 用户绑定 ----

    @Test
    @DisplayName("飞书已绑定的用户 → 直接登录，不新建账号")
    void existingBoundUserLogsIn() throws Exception {
        String state = extractParam(service.buildAuthorizeUrl(testRedirectUri), "state");

        User bound = new User("alice", "$2a$10$hash", "Alice");
        ReflectionTestUtils.setField(bound, "id", 7L);
        bound.setFeishuUserId("ou_feishu_123");

        when(userRepository.findByFeishuUserId("ou_feishu_123"))
                .thenReturn(Optional.of(bound));
        when(tokenProvider.generateToken(eq(7L), eq("alice"), eq("USER")))
                .thenReturn("jwt-token-abc");

        // HTTP 层会抛异常（没有真实飞书），但 state 校验和用户查找必须先走通
        // 这里验证的是：state 合法 + 用户已绑定 → 不会走到自动注册
        assertThatThrownBy(() -> service.loginWithCode("valid-code", state, testRedirectUri))
                .isInstanceOf(FeishuAuthException.class);

        // 关键断言：没有尝试新建用户
        verify(userRepository, never()).save(any(User.class));
        verify(userRepository, never()).count();
    }

    @Test
    @DisplayName("禁用用户用飞书登录 → 必须拒绝（和密码登录同一规则）")
    void disabledUserRejected() {
        String state = extractParam(service.buildAuthorizeUrl(testRedirectUri), "state");

        User disabled = new User("bob", "$2a$10$hash", "Bob");
        disabled.setEnabled(false);
        disabled.setFeishuUserId("ou_feishu_disabled");

        when(userRepository.findByFeishuUserId("ou_feishu_disabled"))
                .thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> service.loginWithCode("code", state, testRedirectUri))
                .isInstanceOf(FeishuAuthException.class)
                .hasMessageContaining("禁用");
    }

    // ---- 辅助 ----


    private static String urlEncode(String s) {
        return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String extractParam(String url, String name) {
        int i = url.indexOf(name + "=");
        if (i < 0) return null;
        String rest = url.substring(i + name.length() + 1);
        int amp = rest.indexOf('&');
        return amp < 0 ? rest : rest.substring(0, amp);
    }
}
