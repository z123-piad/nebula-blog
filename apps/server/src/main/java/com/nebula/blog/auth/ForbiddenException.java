package com.nebula.blog.auth;

/**
 * 权限不足异常。
 *
 * <p>和 {@link AuthException} 分开：
 * <ul>
 *   <li>AuthException → 401（没登录，或者登录态失效）</li>
 *   <li>ForbiddenException → 403（登录了，但角色不够，比如普通用户访问管理后台）</li>
 * </ul>
 *
 * <p>这两个状态码在前端的处理方式不同：401 要跳登录页，403 要提示「无权限」。
 *
 * @author nebula
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
