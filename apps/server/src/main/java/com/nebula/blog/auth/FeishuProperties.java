package com.nebula.blog.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 飞书 OAuth 配置。
 *
 * <h3>为什么单独一个配置类而不是散落在 @Value</h3>
 *
 * <p>飞书登录有 4 个配置项（appId、appSecret、redirectUri、授权地址），
 * 用 {@code @Value} 一个个注入既啰嗦又容易写错字段名。
 * {@code @ConfigurationProperties} 把它们绑成一个对象，
 * 类型安全、IDE 能补全、改配置项只动一个地方。
 *
 * <h3>配置项从哪来</h3>
 *
 * <p>全部走环境变量注入 —— App Secret 是敏感信息，
 * 绝不能写进 application.yml（仓库要推 GitHub）。
 * 没配环境变量时 enabled=false，飞书登录按钮自动隐藏，
 * 不影响本地开发。
 *
 * <p>申请入口：https://open.feishu.cn/app → 创建企业自建应用
 * → 「安全设置」里把重定向 URL 加上。
 *
 * @author nebula
 */
@ConfigurationProperties(prefix = "nebula.feishu")
public class FeishuProperties {

    /** 是否启用飞书登录（没配 appId 时为 false，前端隐藏按钮） */
    private boolean enabled = false;

    /** 飞书应用的 App ID */
    private String appId = "";

    /** 飞书应用的 App Secret（敏感，只从环境变量注入） */
    private String appSecret = "";

    /**
     * 回调地址（固定前缀部分，指向后端）。
     *
     * <p><b>留空时按请求动态推导</b> —— 这是支持多环境访问的关键：
     * 本机 localhost、局域网 IP、公网域名都能用，不用改配置重启。
     *
     * <p>动态推导规则：{@code {scheme}://{host}/api/auth/feishu/callback}，
     * 其中 host 取请求的 Host 头（已含端口），scheme 取 X-Forwarded-Proto
     * （nginx 反代后是 https）或请求本身的 scheme。
     *
     * <p>注意：飞书后台「安全设置」里的重定向 URL 必须和实际访问的地址
     * 完全一致，所以多域名访问时需要在飞书后台配多条。
     */
    private String redirectUri = "";

    /**
     * 前端地址，登录成功/失败后 302 回这里。
     *
     * <p><b>留空时按请求动态推导</b>，规则：
     * <ul>
     *   <li>经 nginx 反代（有 X-Forwarded-Proto）→ 同源，即 {scheme}://{host}</li>
     *   <li>直连后端（localhost:8088 / 局域网IP:8088）→ 前端在 3000 端口</li>
     * </ul>
     */
    private String frontendBaseUrl = "";

    /** 飞书授权页地址（默认国内版，海外版是 accounts.feishu.cn） */
    private String authorizeUrl = "https://open.feishu.cn/open-apis/authen/v1/authorize";

    /** 飞书获取 user_access_token 的接口 */
    private String accessTokenUrl = "https://open.feishu.cn/open-apis/authen/v2/oauth/token";

    /** 飞书获取用户信息的接口 */
    private String userInfoUrl = "https://open.feishu.cn/open-apis/authen/v1/user_info";

    /** 飞书获取 tenant_access_token 的接口（旧版，部分场景仍需） */
    private String tenantTokenUrl = "https://open.feishu.cn/open-apis/auth/v3/tenant_access_token/internal";

    /**
     * 按请求推导回调地址。
     *
     * <p>优先用配置的固定值；留空则从请求的 scheme + host 拼。
     *
     * @param scheme   请求协议（http/https），已考虑 X-Forwarded-Proto
     * @param host     请求 Host 头，含端口（如 localhost:8088、www.houttuynia.cn）
     */
    public String resolveRedirectUri(String scheme, String host) {
        if (redirectUri != null && !redirectUri.isBlank()) {
            return redirectUri;
        }
        return scheme + "://" + host + "/api/auth/feishu/callback";
    }

    /**
     * 按请求推导前端地址。
     *
     * <p>优先用配置的固定值；留空则：经反代时同源，直连时换到 3000 端口。
     *
     * @param scheme      请求协议
     * @param host        请求 Host 头（含端口）
     * @param proxied     是否经过反向代理（nginx 设了 X-Forwarded-Proto）
     */
    public String resolveFrontendBaseUrl(String scheme, String host, boolean proxied) {
        if (frontendBaseUrl != null && !frontendBaseUrl.isBlank()) {
            return frontendBaseUrl;
        }
        if (proxied) {
            // nginx 把 / 和 /api/ 都转发到同一个域名，前端后端同源
            return scheme + "://" + host;
        }
        // 直连后端（:8088）：前端在同主机的 3000 端口
        String hostname = host;
        int colon = host.lastIndexOf(':');
        if (colon > 0) {
            hostname = host.substring(0, colon);
        }
        return "http://" + hostname + ":3000";
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getAppId() { return appId; }
    public void setAppId(String appId) { this.appId = appId; }
    public String getAppSecret() { return appSecret; }
    public void setAppSecret(String appSecret) { this.appSecret = appSecret; }
    public String getRedirectUri() { return redirectUri; }
    public void setRedirectUri(String redirectUri) { this.redirectUri = redirectUri; }
    public String getFrontendBaseUrl() { return frontendBaseUrl; }
    public void setFrontendBaseUrl(String frontendBaseUrl) { this.frontendBaseUrl = frontendBaseUrl; }
    public String getAuthorizeUrl() { return authorizeUrl; }
    public void setAuthorizeUrl(String authorizeUrl) { this.authorizeUrl = authorizeUrl; }
    public String getAccessTokenUrl() { return accessTokenUrl; }
    public void setAccessTokenUrl(String accessTokenUrl) { this.accessTokenUrl = accessTokenUrl; }
    public String getUserInfoUrl() { return userInfoUrl; }
    public void setUserInfoUrl(String userInfoUrl) { this.userInfoUrl = userInfoUrl; }
    public String getTenantTokenUrl() { return tenantTokenUrl; }
    public void setTenantTokenUrl(String tenantTokenUrl) { this.tenantTokenUrl = tenantTokenUrl; }
}
