package com.nebula.blog.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * 安全配置。
 *
 * <h3>关键决策：不用 Spring Security 的默认表单登录</h3>
 *
 * <p>Spring Security 默认会：
 * <ul>
 *   <li>生成一个登录页</li>
 *   <li>用 Session 存登录态</li>
 *   <li>加一堆 CSRF 防护</li>
 * </ul>
 *
 * <p>这些对前后端分离的 JWT 架构都是负担。我们只要：
 * <ol>
 *   <li>一个自定义的 JWT 过滤器</li>
 *   <li>无状态（SessionCreationPolicy.STATELESS）</li>
 *   <li>关掉 CSRF（JWT 放 Header 里，不走 Cookie，天然免疫 CSRF）</li>
 * </ol>
 *
 * <h3>为什么关 CSRF 是安全的</h3>
 *
 * <p>CSRF 攻击依赖「浏览器自动带上 Cookie」。我们把 token 放在
 * Authorization Header 里，浏览器不会自动设置这个头，
 * 攻击者的页面无法伪造。代价是如果哪天改回 Cookie 存 token，必须重新打开 CSRF。
 *
 * <h3>接口权限划分</h3>
 *
 * <table>
 *   <tr><th>路径</th><th>权限</th></tr>
 *   <tr><td>GET /api/articles/**</td><td>公开</td></tr>
 *   <tr><td>GET /api/tags</td><td>公开</td></tr>
 *   <tr><td>POST/PUT/DELETE /api/articles/**</td><td>登录（方法级注解）</td></tr>
 *   <tr><td>POST /api/auth/login, register</td><td>公开</td></tr>
 *   <tr><td>GET /api/auth/me</td><td>登录（方法级注解）</td></tr>
 *   <tr><td>/api/admin/**</td><td>管理员（方法级注解）</td></tr>
 * </table>
 *
 * <p>注意：这里只配了「路径级」的粗粒度规则，细粒度靠
 * {@code @RequireAuth} / {@code @RequireAdmin} 注解。
 * 两层配合，配置文件不会膨胀。
 *
 * @author nebula
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // 1. 关掉 CSRF：JWT 走 Header，不走 Cookie
            .csrf(csrf -> csrf.disable())

            // 2. 跨域：允许前端 dev server
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))

            // 3. 无状态：每次请求独立，服务端不存 session
            .sessionManagement(sm ->
                sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            // 4. 接口权限
            .authorizeHttpRequests(auth -> auth
                // 公开接口
                .requestMatchers(HttpMethod.GET, "/api/articles/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/tags").permitAll()
                .requestMatchers("/api/auth/login", "/api/auth/register").permitAll()
                // 飞书 OAuth 登录（公开，登录本来就不需要先登录）
                .requestMatchers("/api/auth/feishu/**").permitAll()
                // 健康检查
                .requestMatchers("/actuator/**", "/h2-console/**").permitAll()
                // 其余全部需要登录
                // （细粒度由 @RequireAuth / @RequireAdmin 注解控制）
                .anyRequest().authenticated()
            )

            // 5. 注册 JWT 过滤器
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)

            // 6. 未认证时返回 401 而不是 Spring 默认的 403。
            //    区别很重要：前端拿到 401 才知道「去登录」，
            //    403 意味着「你已经登录了但没权限」，处理方式不同。
            .exceptionHandling(eh -> eh
                .authenticationEntryPoint((req, res, ex) -> {
                    res.setStatus(401);
                    res.setContentType("application/json;charset=UTF-8");
                    res.getWriter().write(
                        "{\"status\":401,\"error\":\"Unauthorized\","
                        + "\"message\":\"请先登录\"}");
                })
                .accessDeniedHandler((req, res, ex) -> {
                    res.setStatus(403);
                    res.setContentType("application/json;charset=UTF-8");
                    res.getWriter().write(
                        "{\"status\":403,\"error\":\"Forbidden\","
                        + "\"message\":\"权限不足\"}");
                })
            )

            // 7. H2 控制台需要 iframe
            .headers(h -> h.frameOptions(f -> f.sameOrigin()));

        return http.build();
    }

    /**
     * CORS 配置。
     *
     * <p>只允许配置里的来源，不能用 allowAll ——
     * 那等于任何网站都能带你的 token 调接口。
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        // 白名单只允许配置里的来源，不能用 allowAll ——
        // 那等于任何网站都能带你的 token 调接口。
        // localhost 是本机开发，具体 IP 是局域网其他机器访问时的来源。
        // 用环境变量可覆盖，部署时不用改代码。
        String extra = System.getenv("NEBULA_CORS_EXTRA_ORIGINS");
        java.util.List<String> origins = new java.util.ArrayList<>(java.util.List.of(
                "http://localhost:3000",
                "http://127.0.0.1:3000"
        ));
        if (extra != null && !extra.isBlank()) {
            for (String o : extra.split(",")) {
                String t = o.trim();
                if (!t.isEmpty() && !origins.contains(t)) origins.add(t);
            }
        }
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
