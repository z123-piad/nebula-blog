package com.nebula.blog.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * 修改个人资料的请求体。
 *
 * <p>只允许改「展示信息」，不碰身份字段：
 * <ul>
 *   <li><b>username 不可改</b> —— 它是登录名，也是唯一索引。
 *       改了会让所有引用它的地方（历史文章的作者关联）失效</li>
 *   <li><b>role 不可改</b> —— 提权是管理员的操作，不能自助</li>
 *   <li><b>enabled 不可改</b> —— 同理，禁用是管理员的操作</li>
 * </ul>
 *
 * <p>传 null 表示「不改这一项」，而不是「清空」——
 * 和后端 {@code ArticleRequest.status} 的语义一致。
 * 要清空某个字段，前端传空字符串。
 *
 * @param displayName 显示名
 * @param email       邮箱
 * @param bio         个人简介
 * @author nebula
 */
public record ProfileUpdateRequest(
        @Size(max = 100, message = "显示名最长 100 字符")
        String displayName,

        @Email(message = "邮箱格式不正确")
        @Size(max = 100, message = "邮箱最长 100 字符")
        String email,

        @Size(max = 500, message = "简介最长 500 字符")
        String bio
) {
}
