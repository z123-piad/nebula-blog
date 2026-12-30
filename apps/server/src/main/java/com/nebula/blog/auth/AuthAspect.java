package com.nebula.blog.auth;

import com.nebula.blog.user.User;
import com.nebula.blog.user.UserRepository;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * 权限切面：拦截标注了 {@link RequireAuth} / {@link RequireAdmin} 的方法。
 *
 * <h3>为什么用 AOP 而不是每个方法里写 if</h3>
 *
 * <p>如果每个写接口都写一遍「检查是否登录」，会有两个问题：
 * <ol>
 *   <li>重复代码 —— 加一个接口就抄一遍</li>
 *   <li>容易漏 —— 新人忘了写，接口就裸奔了</li>
 * </ol>
 *
 * <p>用注解 + 切面，权限声明就在方法签名旁边，一眼能看出哪些接口需要登录。
 *
 * <h3>为什么不用 Spring Security 的 @PreAuthorize</h3>
 *
 * <p>能用，但引入完整的 Spring Security 配置对这个项目太重了。
 * 我们只需要「登录」和「管理员」两种判断，自己写切面更直白，
 * 也更容易理解发生了什么 —— 这个项目的目标之一就是学习。
 *
 * <h3>为什么要回数据库查用户</h3>
 *
 * <p>这是最容易踩的坑：JWT 一旦签发就独立于服务端存在，
 * 有效期 7 天。如果管理员在第 1 天禁用了某个用户，
 * 那个用户的 token 到第 7 天前依然有效 ——
 * 只看 {@code SecurityContextHolder} 是发现不了的。
 *
 * <p>所以 {@code @RequireAuth} 会额外查一次库确认用户还在且启用。
 * 代价是每个受保护的请求多一次主键查询（走索引，微秒级），
 * 换来的是「禁用立刻生效」这个必须有的语义。
 *
 * <p>如果将来 QPS 高到这成为瓶颈，可以加一个短 TTL 的本地缓存
 * （比如 30 秒），牺牲一点实时性换性能。现在不用。
 *
 * @author nebula
 */
@Aspect
@Component
public class AuthAspect {

    private final UserRepository userRepository;

    public AuthAspect(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * RequireAuth：要求已登录，且账号处于启用状态。
     *
     * <p>失败时的两种情况，前端处理方式不同：
     * <ul>
     *   <li>没登录 / token 过期 → 401，跳登录页</li>
     *   <li>账号被禁用 → 403，提示「账号已被禁用」，不该跳登录页
     *       （登录也登不进去，跳过去只会循环）</li>
     * </ul>
     */
    @Before("@annotation(requireAuth)")
    public void checkAuth(RequireAuth requireAuth) {
        Long userId = currentUserIdOrThrow();

        // 回数据库确认账号还在、且未被禁用
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AuthException("账号不存在"));

        if (!user.isEnabled()) {
            throw new ForbiddenException("账号已被禁用，请联系管理员");
        }
    }

    /**
     * RequireAdmin：要求已登录、账号启用、且角色是管理员。
     *
     * <p>先查启用（否则禁用的管理员还能操作），
     * 再查角色。分两步是为了返回准确的状态码。
     */
    @Before("@annotation(requireAdmin)")
    public void checkAdmin(RequireAdmin requireAdmin) {
        Long userId = currentUserIdOrThrow();

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AuthException("账号不存在"));

        if (!user.isEnabled()) {
            throw new ForbiddenException("账号已被禁用，请联系管理员");
        }

        if (user.getRole() != User.Role.ADMIN && !java.util.Arrays.asList(requireAdmin.also()).contains(user.getRole())) {
            throw new ForbiddenException("当前角色无权执行此操作");
        }
    }

    /**
     * 从 SecurityContext 取当前用户 id。
     *
     * <p>principal 是 JwtAuthFilter 放进去的 userId（Long）。
     * 如果是空的，说明没带 token 或 token 无效。
     */
    private Long currentUserIdOrThrow() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null) {
            throw new AuthException("请先登录");
        }

        Object principal = auth.getPrincipal();
        if (principal instanceof Long id) {
            return id;
        }

        // 理论上不会走到这里。真走到了说明 SecurityContext 被别的东西改过，
        // 宁可报错也不要放过一个没验证的请求。
        throw new AuthException("登录状态异常，请重新登录");
    }
}
