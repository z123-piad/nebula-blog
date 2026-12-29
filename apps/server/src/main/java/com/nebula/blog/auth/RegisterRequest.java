package com.nebula.blog.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 注册请求。
 *
 * <p>用 record 而不是 class：不可变、自动 equals/hashCode、代码短。
 * 字段上的注解就是校验规则的唯一真相来源 —— 不用再去文档里查。
 *
 * @param username 登录名，3-50 字符
 * @param password 密码，6-100 字符
 * @param displayName 显示名，可空（空则用 username）
 * @param email    邮箱，可空
 */
public record RegisterRequest(
        @NotBlank(message = "用户名不能为空")
        @Size(min = 3, max = 50, message = "用户名长度必须在 3-50 之间")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 100, message = "密码长度必须在 6-100 之间")
        String password,

        @Size(max = 100, message = "显示名最长 100 字符")
        String displayName,

        @Size(max = 100, message = "邮箱最长 100 字符")
        String email
) {}
