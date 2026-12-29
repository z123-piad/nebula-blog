package com.nebula.blog.auth;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 密码哈希工具。
 *
 * <h3>为什么用 BCrypt 而不是 MD5/SHA-256</h3>
 *
 * <p>MD5 和 SHA-256 是<strong>通用哈希</strong>，为「快」而设计。
 * 密码哈希恰恰需要「慢」—— 慢到暴力破解不可行。
 *
 * <p>BCrypt 有三个关键特性：
 * <ol>
 *   <li><b>内置盐（salt）</b> —— 每次哈希都随机生成，同样的密码哈希值不同，
 *       防止彩虹表攻击</li>
 *   <li><b>可调成本因子（cost factor）</b> —— 控制迭代次数，机器变快就调高</li>
 *   <li><b>算法本身慢</b> —— 故意设计成慢，增加破解成本</li>
 * </ol>
 *
 * <h3>为什么不自己实现哈希</h3>
 *
 * <p>自己实现密码哈希是安全领域的经典错误 —— 比如忘记加盐、用错迭代次数、
 * 没处理好编码。Spring Security 的 BCryptPasswordEncoder 是审计过的实现，直接用。
 *
 * <h3>成本因子选多少</h3>
 *
 * <p>默认 10（2^10 = 1024 次迭代），单次哈希约 100ms。
 * 这是登录频率和安全性的平衡点：用户登录等 100ms 感知不到，
 * 但暴力破解每秒只能试 10 次。
 *
 * @author nebula
 */
@Component
public class PasswordHasher {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    /** 生成密码哈希（自带随机盐） */
    public String hash(String rawPassword) {
        return encoder.encode(rawPassword);
    }

    /** 校验密码是否匹配 */
    public boolean matches(String rawPassword, String storedHash) {
        return encoder.matches(rawPassword, storedHash);
    }
}
