package com.nebula.blog.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 令牌工具：签发、解析、校验。
 *
 * <h3>为什么选 JWT 而不是 Session</h3>
 *
 * <table>
 *   <tr><th></th><th>Session</th><th>JWT</th></tr>
 *   <tr><td>存储位置</td><td>服务端内存/Redis</td><td>客户端 Cookie/Header</td></tr>
 *   <tr><td>水平扩展</td><td>需要共享 Session 存储</td><td>天然无状态</td></tr>
 *   <tr><td>登出</td><td>删除服务端记录即可</td><td>需要额外机制（黑名单/短有效期）</td></tr>
 *   <tr><td>跨域</td><td>麻烦</td><td>简单（放 Header 里）</td></tr>
 * </table>
 *
 * <p>博客是前后端分离 + 将来可能多端（Web/PWA/桌面），JWT 更合适。
 * 代价是「登出不能立刻失效」—— 我们用 7 天有效期 + 前端删除 token 来缓解。
 * 真要立刻失效，加一个 Redis 黑名单就行（M6 规划里有）。
 *
 * <h3>为什么 HS256 而不是 RS256</h3>
 *
 * HS256 用同一个密钥签发和验证，够用且简单。
 * RS256（非对称）的价值是「验证方不需要签发密钥」，
 * 只有在多个服务验证 token、但只有一个服务签发时才需要。当前场景用不上。
 *
 * @author nebula
 */
@Component
public class JwtTokenProvider {

    private final SecretKey key;
    private final long expirationMs;

    public JwtTokenProvider(
            @Value("${nebula.security.jwt-secret}") String secret,
            @Value("${nebula.security.jwt-expiration}") long expirationMs) {
        // jjwt 0.12+ 要求密钥至少 256 位（32 字节），否则 HS256 直接拒绝
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    /**
     * 签发 token。
     *
     * @param userId   用户 id（放进 subject）
     * @param username 登录名（放进 claim，避免每次查库）
     * @param role     角色（放进 claim，权限判断不用查库）
     */
    public String generateToken(Long userId, String username, String role) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);

        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("role", role)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    /**
     * 解析并校验 token。
     *
     * @throws AuthException token 无效、过期、签名不匹配
     */
    public Claims parseToken(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (Exception e) {
            // 故意不把原始异常信息返回给调用方 —— 那可能泄露密钥或内部结构
            throw new AuthException("登录状态无效或已过期");
        }
    }

    /** 从 token 里取用户 id */
    public Long getUserId(Claims claims) {
        return Long.valueOf(claims.getSubject());
    }

    /** token 剩余有效期（毫秒），用于前端判断是否要刷新 */
    public long getRemainingMs(Claims claims) {
        Date exp = claims.getExpiration();
        if (exp == null) return 0;
        return Math.max(0, exp.getTime() - System.currentTimeMillis());
    }
}
