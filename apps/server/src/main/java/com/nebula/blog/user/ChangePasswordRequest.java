package com.nebula.blog.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 修改密码的请求体。
 *
 * <p>必须同时提供旧密码和新密码 —— 只验证旧密码是为了防止
 * 「session 被盗用后攻击者直接改密码」，多一道确认。
 *
 * <p>飞书登录创建的账号没有本地密码（passwordHash 以
 * {@code feishu:} 开头），这种账号不能用这个接口改密码，
 * 会直接报错 —— 它的凭据在飞书那边。
 *
 * @param oldPassword 旧密码（飞书账号会失败）
 * @param newPassword 新密码
 * @author nebula
 */
public record ChangePasswordRequest(
        @NotBlank(message = "旧密码不能为空")
        String oldPassword,

        @NotBlank(message = "新密码不能为空")
        @Size(min = 8, max = 100, message = "密码长度需 8-100 位")
        String newPassword
) {
}
