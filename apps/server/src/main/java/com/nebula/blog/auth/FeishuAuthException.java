package com.nebula.blog.auth;

/**
 * 飞书 OAuth 相关的异常。
 *
 * <h3>为什么不复用 AuthException</h3>
 *
 * <p>{@code AuthException} 的语义是「本地认证失败」（密码错、用户不存在），
 * 状态码是 401。飞书登录失败是另一回事：
 * <ul>
 *   <li>飞书返回 code 无效 / 已过期 → 用户该重试，不是密码错</li>
 *   <li>飞书服务不可用 → 系统问题，该返回 502</li>
 *   <li>用户在飞书授权页点了拒绝 → 该返回 403</li>
 * </ul>
 * 混用会让前端没法区分「该重新登录」和「该稍后重试」。
 *
 * <p>这里用一个带 HTTP 状态码的异常，Controller 层捕获后映射。
 *
 * @author nebula
 */
public class FeishuAuthException extends RuntimeException {

    private final int httpStatus;

    public FeishuAuthException(String message, int httpStatus) {
        super(message);
        this.httpStatus = httpStatus;
    }

    public FeishuAuthException(String message, int httpStatus, Throwable cause) {
        super(message, cause);
        this.httpStatus = httpStatus;
    }

    public int getHttpStatus() { return httpStatus; }
}
