package com.nebula.blog.auth;

import com.nebula.blog.user.User;

/**
 * 用户信息响应。
 *
 * <p><b>关键设计：绝不返回 passwordHash。</b>
 * record 的字段就是暴露给前端的全部 —— 想不小心泄露都难。
 *
 * <p>如果哪天要加字段（比如头像），在这个 record 里加，
 * 而不是直接把 Entity 丢出去。
 *
 * @param id          用户 id
 * @param username    登录名
 * @param displayName 显示名
 * @param email       邮箱
 * @param role        角色（USER / ADMIN）
 * @param enabled     是否启用
 * @param createdAt   创建时间
 */
public record UserResponse(
        Long id,
        String username,
        String displayName,
        String email,
        String role,
        boolean enabled,
        String createdAt
) {

    /** 从实体转换。所有返回用户信息的地方都走这个方法。 */
    public static UserResponse from(User u) {
        return new UserResponse(
                u.getId(),
                u.getUsername(),
                u.getDisplayName(),
                u.getEmail(),
                u.getRole().name(),
                u.isEnabled(),
                u.getCreatedAt() == null ? null : u.getCreatedAt().toString()
        );
    }
}
