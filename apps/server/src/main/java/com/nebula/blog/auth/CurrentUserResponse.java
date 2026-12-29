package com.nebula.blog.auth;

/**
 * 当前用户响应。
 *
 * <p>和 {@link UserResponse} 分开，因为 /me 接口将来可能返回
 * 额外信息（比如未读通知数），而列表接口不需要。
 * 现在结构一样，但语义不同 —— 分开是为了将来不互相牵连。
 *
 * @param user 当前登录的用户
 */
public record CurrentUserResponse(UserResponse user) {}
