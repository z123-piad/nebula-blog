package com.nebula.blog.auth;

import java.lang.annotation.*;

/**
 * 标注在 Controller 方法上，要求请求必须已登录。
 *
 * <p>用法：
 * <pre>
 * &#64;RequireAuth
 * &#64;PostMapping("/articles")
 * public ArticleResponse create(...) { ... }
 * </pre>
 *
 * <p>实现由 {@link AuthAspect} 完成（AOP）。
 *
 * <p><b>和 {@link RequireAdmin} 的区别</b>：RequireAuth 只要求登录，
 * 但还要确认用户处于启用状态 —— 因为 token 一旦签发就有 7 天有效期，
 * 中途被禁用的话，token 仍然有效。只查 SecurityContext 是查不出这件事的，
 * 必须回数据库确认。
 *
 * @author nebula
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireAuth {
}
