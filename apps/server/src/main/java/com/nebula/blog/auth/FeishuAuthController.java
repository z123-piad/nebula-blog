package com.nebula.blog.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 飞书登录接口。
 *
 * <h3>两个端点</h3>
 *
 * <table>
 *   <tr><th>端点</th><th>作用</th></tr>
 *   <tr><td>GET /api/auth/feishu/authorize</td><td>返回飞书授权页 URL，前端 window.location 跳过去</td></tr>
 *   <tr><td>GET /api/auth/feishu/callback</td><td>飞书回调，用 code 换 JWT，302 重定向回前端</td></tr>
 * </table>
 *
 * <h3>为什么回调是 302 而不是返回 JSON</h3>
 *
 * <p>飞书的 OAuth 流程要求回调地址是一个能被浏览器直接打开的 URL。
 * 飞书授权完成后会 302 跳到我们配的 redirectUri，
 * 所以这个端点必须输出一个 HTML/重定向响应，不能是 JSON。
 *
 * <p>重定向目标带上 token，前端页面读取后立刻存 localStorage 并清理 URL。
 *
 * <h3>安全</h3>
 *
 * <ul>
 *   <li>两个端点都是公开的（不在 SecurityConfig 的 authenticated 里）——
 *       登录本来就不需要先登录</li>
 *   <li>state 校验在 Service 里做，这里只透传</li>
 *   <li>失败时重定向回前端带 error 参数，不把飞书的原始错误暴露给用户</li>
 * </ul>
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/auth/feishu")
public class FeishuAuthController {

    private final FeishuAuthService feishuAuthService;
    private final FeishuProperties props;

    public FeishuAuthController(FeishuAuthService feishuAuthService, FeishuProperties props) {
        this.feishuAuthService = feishuAuthService;
        this.props = props;
    }

    /**
     * 获取飞书授权页 URL。
     *
     * <p>前端调这个接口拿到 URL 后直接跳转：
     * <pre>
     * const { url } = await $fetch('/api/auth/feishu/authorize')
     * window.location.href = url
     * </pre>
     *
     * <p>为什么要后端生成而不是前端拼：state 必须后端生成并记住，
     * 前端拼不出「后端认识的 state」。
     *
     * @return {@code {"url": "https://open.feishu.cn/open-apis/authen/v1/authorize?..."}}
     */
    @GetMapping("/authorize")
    public AuthorizeResponse authorize(HttpServletRequest req) {
        if (!props.isEnabled()) {
            throw new FeishuAuthException("飞书登录未配置", 501);
        }
        return new AuthorizeResponse(feishuAuthService.buildAuthorizeUrl(resolveRedirectUri(req)));
    }

    /**
     * 查询飞书登录是否已配置。
     *
     * <p>前端启动时调一次，决定要不要显示「飞书登录」按钮。
     * 没配 appId 时返回 enabled=false，按钮直接隐藏 ——
     * 比点了才报 501 体验好。
     *
     * <p>为什么不放在 authorize 里一起返回：authorize 会生成 state
     * 并存进 Map，只为判断「显不显示按钮」就消耗一个 state 不划算。
     */
    @GetMapping("/enabled")
    public EnabledResponse enabled() {
        return new EnabledResponse(props.isEnabled()
                && !props.getAppId().isBlank());
    }

    /**
     * 飞书回调端点。
     *
     * <p>飞书授权完成后 302 到这里，带 {@code code} 和 {@code state}。
     * 我们换到 JWT 后，再 302 回前端页面，token 放在 query 里。
     *
     * <p>失败时不返回 JSON，而是重定向回前端带 {@code error} ——
     * 因为此时用户在浏览器里，返回 JSON 会显示一堆裸数据。
     *
     * @param code   飞书授权码
     * @param state  CSRF 防护随机串
     * @param resp   用于 302 重定向
     */
    @GetMapping("/callback")
    public void callback(@RequestParam(value = "code", required = false) String code,
                         @RequestParam(value = "state", required = false) String state,
                         @RequestParam(value = "error", required = false) String error,
                         HttpServletRequest req,
                         HttpServletResponse resp) throws IOException {

        // 用户在飞书授权页点了拒绝
        if (error != null && !error.isBlank()) {
            redirect(resp, resolveFrontendBase(req) + "/login?error=" + urlEncode("已取消飞书登录"));
            return;
        }

        try {
            AuthResponse result = feishuAuthService.loginWithCode(code, state, resolveRedirectUri(req));
            // token 放 query，前端读取后立刻删掉 URL 里的 token
            redirect(resp, resolveFrontendBase(req)
                    + "/auth/feishu/callback?token=" + urlEncode(result.token())
                    + "&user=" + urlEncode(toJson(result.user())));
        } catch (FeishuAuthException e) {
            redirect(resp, resolveFrontendBase(req) + "/login?error=" + urlEncode(e.getMessage()));
        } catch (Exception e) {
            redirect(resp, resolveFrontendBase(req) + "/login?error=" + urlEncode("飞书登录失败，请重试"));
        }
    }

    /**
     * 从请求推导回调地址（指向后端）。
     *
     * <p>支持三种访问方式，不用改配置重启：
     * <ul>
     *   <li>本机：{@code http://localhost:8088/api/auth/feishu/callback}</li>
     *   <li>局域网：{@code http://192.168.x.x:8088/api/auth/feishu/callback}</li>
     *   <li>公网（经 nginx 反代）：{@code https://www.houttuynia.cn/api/auth/feishu/callback}</li>
     * </ul>
     */
    private String resolveRedirectUri(HttpServletRequest req) {
        return props.resolveRedirectUri(schemeOf(req), hostOf(req));
    }

    /**
     * 从请求推导前端地址（登录后 302 回这里）。
     */
    private String resolveFrontendBase(HttpServletRequest req) {
        boolean proxied = req.getHeader("X-Forwarded-Proto") != null;
        return props.resolveFrontendBaseUrl(schemeOf(req), hostOf(req), proxied);
    }

    /** 请求协议：反代场景优先取 X-Forwarded-Proto */
    private static String schemeOf(HttpServletRequest req) {
        String forwarded = req.getHeader("X-Forwarded-Proto");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return req.getScheme();
    }

    /** 请求 Host 头（含端口），没有时退回本地地址 */
    private static String hostOf(HttpServletRequest req) {
        String host = req.getHeader("Host");
        return host != null && !host.isBlank() ? host : "localhost:8088";
    }

    private static void redirect(HttpServletResponse resp, String url) throws IOException {
        resp.setStatus(HttpStatus.FOUND.value());
        resp.sendRedirect(url);
    }

    private static String urlEncode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String toJson(UserResponse u) {
        // 手工拼 JSON，避免为一个 redirect 参数引入序列化依赖
        return "{\"id\":" + u.id()
                + ",\"username\":\"" + escape(u.username()) + "\""
                + ",\"displayName\":\"" + escape(u.displayName()) + "\""
                + ",\"role\":\"" + escape(u.role()) + "\"}";
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** 授权 URL 响应 */
    public record AuthorizeResponse(String url) {}

    /** 飞书登录是否可用 */
    public record EnabledResponse(boolean enabled) {}
}
