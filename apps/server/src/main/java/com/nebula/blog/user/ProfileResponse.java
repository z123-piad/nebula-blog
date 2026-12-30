package com.nebula.blog.user;

/**
 * 个人资料响应。
 *
 * <p>比 {@link com.nebula.blog.auth.UserResponse} 多两个字段：
 * {@code bio} 和 {@code avatarUrl}。为什么不直接扩展 UserResponse ——
 * 它被用户管理、登录响应等多处复用，加字段会让所有地方都带上
 * 这两个通常没用的字段。分开各自精确。
 *
 * <p><b>同样绝不返回 passwordHash。</b>
 *
 * @param id          用户 id
 * @param username    登录名
 * @param displayName 显示名
 * @param email       邮箱
 * @param bio         个人简介
 * @param avatarUrl   头像 URL
 * @param role        角色
 * @param enabled     是否启用
 * @param createdAt   注册时间
 * @author nebula
 */
public record ProfileResponse(
        Long id,
        String username,
        String displayName,
        String email,
        String bio,
        String avatarUrl,
        String role,
        boolean enabled,
        String createdAt
) {

    public static ProfileResponse from(User u) {
        return new ProfileResponse(
                u.getId(),
                u.getUsername(),
                u.getDisplayName(),
                u.getEmail(),
                u.getBio(),
                u.getAvatarUrl(),
                u.getRole().name(),
                u.isEnabled(),
                u.getCreatedAt() == null ? null : u.getCreatedAt().toString()
        );
    }
}
