package com.nebula.blog.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import io.jsonwebtoken.Claims;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * JWT 认证过滤器。
 *
 * <h3>它在请求处理流程中的位置</h3>
 *
 * <pre>
 * 客户端请求
 *    ↓
 * [JwtAuthFilter]  ← 本类：从 Header 取 token，解析，塞进 SecurityContext
 *    ↓
 * [DispatcherServlet] → 找到 Controller 方法
 *    ↓
 * [@RequireAuth / @RequireAdmin]  ← 方法级注解，再校验一次
 *    ↓
 * Controller 业务逻辑
 * </pre>
 *
 * <h3>为什么两道关卡</h3>
 *
 * <p>过滤器负责「认证」（你是谁），注解负责「授权」（你能做什么）。
 * 分开的好处：过滤器只跑一次，注解可以精确到每个接口。
 *
 * <h3>为什么继承 OncePerRequestFilter</h3>
 *
 * <p>Spring 的过滤器链可能被多次调用（比如 forward、error 页面），
 * OncePerRequestFilter 保证同一个请求只执行一次，避免重复解析 token。
 *
 * <h3>认证失败不中断请求</h3>
 *
 * <p>token 无效时，我们<strong>不</strong>抛异常，而是让 SecurityContext 保持空。
 * 这样公开接口（文章列表、详情）在没登录时也能正常访问，
 * 只有标注了 {@code @RequireAuth} 的接口才会被拦。
 *
 * @author nebula
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtTokenProvider tokenProvider;

    private final com.nebula.blog.user.UserRepository users;
    public JwtAuthFilter(JwtTokenProvider tokenProvider, com.nebula.blog.user.UserRepository users) {
        this.users = users;
        this.tokenProvider = tokenProvider;
    }

    // Re-establish the authenticated principal during Spring MVC async completion.
    @Override
    protected boolean shouldNotFilterAsyncDispatch() { return false; }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        // 1. 从 Authorization 头取 token
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(7);

        // 2. 解析 token。无效就跳过（不中断），让公开接口继续走
        try {
            Claims claims = tokenProvider.parseToken(token);

            // 3. 防止重复解析：已经认证过就不再处理
            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                Long userId = tokenProvider.getUserId(claims);
                String username = claims.get("username", String.class);
                var current = users.findById(userId).filter(com.nebula.blog.user.User::isEnabled)
                        .orElseThrow(() -> new AuthException("账号不可用"));
                String role = current.getRole().name();

                // 4. 构造认证对象，塞进 SecurityContext
                //    authorities 用 "ROLE_" 前缀，是 Spring Security 的约定
                var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role));
                var authentication = new UsernamePasswordAuthenticationToken(
                        userId, null, authorities);
                authentication.setDetails(
                        new WebAuthenticationDetailsSource().buildDetails(request));

                SecurityContextHolder.getContext().setAuthentication(authentication);

                // 把用户名和角色也放进请求属性，方便 Controller 直接用
                request.setAttribute("authUserId", userId);
                request.setAttribute("authUsername", username);
                request.setAttribute("authRole", role);
            }
        } catch (AuthException e) {
            // token 无效：不抛异常，SecurityContext 保持空
            // 如果接口需要认证，@RequireAuth 会拦下来返回 401
        }

        filterChain.doFilter(request, response);
    }
}
