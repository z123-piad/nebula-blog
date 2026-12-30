package com.nebula.blog.auth;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

/**
 * 认证接口。
 *
 * <p>全部是公开接口（不需要登录），除了 {@code /api/auth/me}。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    private final com.nebula.blog.cache.RequestGuard guard;
    public AuthController(AuthService authService, com.nebula.blog.cache.RequestGuard guard) {
        this.guard = guard;
        this.authService = authService;
    }

    /**
     * 注册。
     *
     * <p>返回 201 + 用户信息 + token，让前端注册完直接登录态。
     */
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest req, jakarta.servlet.http.HttpServletRequest http) {
        guard.limit("register:"+http.getRemoteAddr(), 12, 60);
        guard.verify(http.getHeader("X-Challenge-Id"),http.getHeader("X-Challenge-Answer"));
        AuthResponse res = authService.register(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    /**
     * 登录。
     *
     * <p>返回 200 + token。token 由前端存到 localStorage，
     * 之后每个请求带 Authorization: Bearer {token}。
     */
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req, jakarta.servlet.http.HttpServletRequest http) {
        guard.beforeLogin(req.username(),http.getHeader("X-Challenge-Id"),http.getHeader("X-Challenge-Answer"));
        try {
            AuthResponse response=authService.login(req);
            guard.success(req.username());
            return response;
        } catch(AuthException e){guard.failed(req.username());throw e;}
    }

    /**
     * 当前登录用户。
     *
     * <p>前端启动时调这个接口恢复登录态（token 还在但页面刷新了）。
     *
     * <p>除了查用户，还要确认账号没被禁用：
     * token 有效期 7 天，中途被禁用的话 token 依然有效，
     * 但这个接口返回的信息应该反映真实状态 ——
     * 返回一个「已禁用」的用户，前端才知道该提示而不是当没事。
     */
    @GetMapping("/me")
    public CurrentUserResponse me() {
        var auth = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Long userId)) {
            throw new AuthException("未登录");
        }
        return authService.getCurrentUser(userId);
    }

    /**
     * 登出。
     *
     * <p>JWT 是无状态的，服务端不存 session，所以「登出」
     * 实际上是前端删除 token。这个接口存在的意义是：
     * 语义上让前端有一个明确的登出动作，
     * 将来加 token 黑名单时在这里加逻辑。
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent().build();
    }
}
