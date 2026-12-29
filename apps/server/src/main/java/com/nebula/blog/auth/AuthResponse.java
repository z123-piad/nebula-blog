package com.nebula.blog.auth;

/**
 * 认证响应。
 *
 * <p>登录和注册都返回这个结构，前端拿到 token 后存起来，
 * 拿 user 填充界面。
 *
 * @param token JWT 令牌
 * @param user  用户信息（不含密码哈希）
 */
public record AuthResponse(String token, UserResponse user) {}
