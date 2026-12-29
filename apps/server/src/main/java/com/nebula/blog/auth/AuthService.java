package com.nebula.blog.auth;

import com.nebula.blog.user.DuplicateUserException;
import com.nebula.blog.user.User;
import com.nebula.blog.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 认证业务逻辑。
 *
 * <h3>为什么所有方法都加 @Transactional</h3>
 *
 * <p>注册要「查重 + 存用户」两步，必须在同一个事务里 ——
 * 否则两个并发注册可能同时通过查重，导致重复数据。
 * 数据库唯一索引是最后兜底，但业务层也要防。
 *
 * <h3>为什么登录要单独查 enabled</h3>
 *
 * <p>如果只查 username，被禁用的用户也能登录。
 * 用 {@code findByUsernameAndEnabled} 一次查出来，
 * 比查出来再判断少一次数据库交互。
 *
 * @author nebula
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final JwtTokenProvider tokenProvider;

    public AuthService(UserRepository userRepository,
                       PasswordHasher passwordHasher,
                       JwtTokenProvider tokenProvider) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.tokenProvider = tokenProvider;
    }

    /**
     * 注册。
     *
     * <p>流程：
     * <ol>
     *   <li>校验用户名唯一</li>
     *   <li>校验邮箱唯一（邮箱可空，空则跳过）</li>
     *   <li>哈希密码（BCrypt 自带盐）</li>
     *   <li>保存用户（第一个注册的自动成为管理员）</li>
     *   <li>签发 token（注册完直接登录态）</li>
     * </ol>
     *
     * <p><b>为什么第一个用户是管理员</b>：
     * 否则系统建好后没有任何人能进管理后台，
     * 得手工改数据库 —— 那是最容易出错的运维方式。
     * 博客场景下注册是开放的，第一个注册的人就是站长本人，
     * 这个假设成立。如果以后改成「邀请制注册」，这里要重新考虑。
     *
     * @throws DuplicateUserException 用户名或邮箱已存在
     */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        // 1. 用户名唯一
        if (userRepository.existsByUsername(req.username())) {
            // 409 而不是 401：这是资源冲突，不是认证失败
            throw new DuplicateUserException("用户名已存在");
        }

        // 2. 邮箱唯一（可空，空则跳过）
        String email = blankToNull(req.email());
        if (email != null && userRepository.existsByEmail(email)) {
            throw new DuplicateUserException("邮箱已被注册");
        }

        // 3. 哈希密码
        String hash = passwordHasher.hash(req.password());

        // 4. 显示名默认用用户名
        String displayName = blankToNull(req.displayName());
        if (displayName == null) displayName = req.username();

        // 5. 保存。第一个用户自动成为管理员
        boolean isFirstUser = userRepository.count() == 0;
        User user = new User(req.username(), hash, displayName);
        user.setEmail(email);
        if (isFirstUser) {
            user.setRole(User.Role.ADMIN);
        }
        User saved = userRepository.save(user);

        // 6. 签发 token
        String token = tokenProvider.generateToken(
                saved.getId(), saved.getUsername(), saved.getRole().name());

        return new AuthResponse(token, UserResponse.from(saved));
    }

    /**
     * 登录。
     *
     * <p>流程：
     * <ol>
     *   <li>按用户名 + enabled 查用户（一次查询，不用查两次）</li>
     *   <li>校验密码</li>
     *   <li>签发 token</li>
     * </ol>
     *
     * <p><b>安全说明</b>：故意返回统一的错误信息「用户名或密码错误」，
     * 不区分「用户不存在」和「密码错误」——
     * 否则攻击者可以用错误信息枚举出哪些用户名存在。
     *
     * @throws AuthException 用户不存在、已禁用、或密码错误
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        // 1. 只查启用的用户 —— 禁用用户不能登录
        User user = userRepository
                .findByUsernameAndEnabled(req.username(), true)
                .orElseThrow(() -> new AuthException("用户名或密码错误"));

        // 2. 校验密码
        if (!passwordHasher.matches(req.password(), user.getPasswordHash())) {
            // 同样返回统一错误，不泄露「密码错了」还是「用户不存在」
            throw new AuthException("用户名或密码错误");
        }

        // 3. 签发 token
        String token = tokenProvider.generateToken(
                user.getId(), user.getUsername(), user.getRole().name());

        return new AuthResponse(token, UserResponse.from(user));
    }

    /**
     * 获取当前用户信息。
     *
     * <p>从 SecurityContext 拿 userId，再查库 ——
     * 不用 token 里的 claim，因为用户可能改了显示名或角色。
     *
     * <p>同时检查启用状态：token 有 7 天有效期，
     * 中途被禁用的用户 token 仍然有效，
     * 但这里必须返回真实状态，否则前端会把已禁用的人当正常人对待。
     *
     * @throws AuthException 用户已被删除（token 还有效但用户没了）
     * @throws ForbiddenException 用户已被禁用
     */
    @Transactional(readOnly = true)
    public CurrentUserResponse getCurrentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AuthException("账号不存在"));

        if (!user.isEnabled()) {
            throw new ForbiddenException("账号已被禁用，请联系管理员");
        }

        return new CurrentUserResponse(UserResponse.from(user));
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
