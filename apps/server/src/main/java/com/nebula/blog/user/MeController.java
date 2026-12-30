package com.nebula.blog.user;

import com.nebula.blog.article.ArticleRepository;
import com.nebula.blog.article.ArticleResponse;
import com.nebula.blog.auth.AuthException;
import com.nebula.blog.auth.PasswordHasher;
import com.nebula.blog.auth.RequireAuth;
import com.nebula.blog.auth.UserResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

/**
 * 「我的」接口 —— 个人中心。
 *
 * <h3>和 AdminUserController 的区别</h3>
 *
 * <p>那个是「站长看别人」（改别人的角色、禁用别人），
 * 这个是「用户看自己」（改自己的资料、密码、看自己的文章）。
 * 权限模型完全不同：这里只要 {@code @RequireAuth}，
 * 操作对象永远是当前登录者，不接受路径里的 id ——
 * 这样从根上杜绝「越权改别人资料」。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final UserRepository userRepository;
    private final ArticleRepository articleRepository;
    private final PasswordHasher passwordHasher;

    public MeController(UserRepository userRepository,
                        ArticleRepository articleRepository,
                        PasswordHasher passwordHasher) {
        this.userRepository = userRepository;
        this.articleRepository = articleRepository;
        this.passwordHasher = passwordHasher;
    }

    /**
     * 当前用户的资料。
     *
     * <p>比 {@code /api/auth/me} 多返回 bio 和 avatarUrl ——
     * 个人中心要展示这些，而导航栏只需要用户名和角色。
     * 分开是为了让轻量接口保持轻量。
     */
    @RequireAuth
    @GetMapping
    public ProfileResponse profile() {
        return ProfileResponse.from(findCurrent());
    }

    /**
     * 修改个人资料。
     *
     * <p>传 null 的字段不改，传空字符串则清空 ——
     * 前端要区分「没动这个输入框」和「清空了」。
     */
    @RequireAuth
    @PutMapping
    public ProfileResponse update(@Valid @RequestBody ProfileUpdateRequest req) {
        var user = findCurrent();

        // 邮箱有唯一索引，改之前先查有没有被别人占用
        if (req.email() != null && !req.email().isBlank()
                && !req.email().equals(user.getEmail())
                && userRepository.existsByEmail(req.email())) {
            throw new IllegalArgumentException("该邮箱已被其他账号使用");
        }

        if (req.displayName() != null) {
            user.setDisplayName(req.displayName().isBlank() ? null : req.displayName().trim());
        }
        if (req.email() != null) {
            user.setEmail(req.email().isBlank() ? null : req.email().trim());
        }
        if (req.bio() != null) {
            user.setBio(req.bio().isBlank() ? null : req.bio().trim());
        }

        return ProfileResponse.from(userRepository.save(user));
    }

    /**
     * 修改密码。
     *
     * <p>改完不返回新 token —— 旧 token 依然有效直到过期，
     * 这是 JWT 的正常行为（无状态，服务端不知道密码改了）。
     * 要「改密码立即踢掉其他会话」，得引入 token 黑名单，
     * 那是另一个需求。
     */
    @RequireAuth
    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest req) {

        var user = findCurrent();

        // 飞书登录的账号没有本地密码，不能用这个接口改
        String hash = user.getPasswordHash();
        if (hash == null || hash.startsWith("feishu:")) {
            throw new IllegalArgumentException(
                    "该账号通过飞书登录，没有本地密码。请在飞书侧修改凭据。");
        }

        if (!passwordHasher.matches(req.oldPassword(), hash)) {
            // 故意不区分「旧密码错」和「用户不存在」，避免账号枚举
            throw new AuthException("旧密码不正确");
        }

        user.setPasswordHash(passwordHasher.hash(req.newPassword()));
        userRepository.save(user);
        return ResponseEntity.noContent().build();
    }

    /**
     * 我写的文章（含草稿）。
     *
     * <p>草稿对外不可见，但作者自己要能看到 —— 这就是为什么
     * 这个接口和前台的 {@code /api/articles} 分开：
     * 前台只返回已发布，这个按 authorId 查且不过滤状态。
     */
    @RequireAuth
    @GetMapping("/articles")
    public Page<ArticleResponse> myArticles(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);

        Long userId = currentUserId();
        return articleRepository
                .findByAuthorId(userId,
                        PageRequest.of(safePage, safeSize,
                                Sort.by(Sort.Direction.DESC, "updatedAt")))
                .map(ArticleResponse::summaryOf);
    }

    /** 取当前登录用户（带校验） */
    private com.nebula.blog.user.User findCurrent() {
        return userRepository.findById(currentUserId())
                .orElseThrow(() -> new AuthException("登录态对应的用户不存在"));
    }

    /** 从 SecurityContext 取当前用户 id */
    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Long id)) {
            throw new AuthException("未登录");
        }
        return id;
    }
}
