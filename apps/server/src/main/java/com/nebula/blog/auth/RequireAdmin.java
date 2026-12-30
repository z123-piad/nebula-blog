package com.nebula.blog.auth;

import java.lang.annotation.*;

/**
 * 标注在 Controller 方法上，要求请求者必须是管理员。
 *
 * <p>和 {@link RequireAuth} 分开，因为失败时返回的状态码不同：
 * <ul>
 *   <li>RequireAuth 失败 → 401（没登录）</li>
 *   <li>RequireAdmin 失败 → 401 或 403（登录了但不是管理员）</li>
 * </ul>
 *
 * @author nebula
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireAdmin {
    com.nebula.blog.user.User.Role[] also() default {};
}
