package com.nebula.blog.user;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 用户实体。
 *
 * <p>几个关键设计决策：
 *
 * <ul>
 *   <li><b>username 唯一索引</b> —— 登录名不能重复，数据库层面兜底</li>
 *   <li><b>email 可空</b> —— 博客不需要邮箱也能用，M3 评论时再考虑</li>
 *   <li><b>enabled 字段</b> —— 禁用用户而不是删除，保留历史文章的作者信息</li>
 *   <li><b>passwordHash 而不是 password</b> —— 字段名就提醒不要存明文</li>
 * </ul>
 *
 * <p>为什么不继承一个 BaseEntity：只有两个时间字段，为它抽象一层不值得。
 * 等有更多实体时再考虑。
 *
 * @author nebula
 */
@Entity
@Table(name = "users", indexes = {
        @Index(name = "idx_users_username", columnList = "username", unique = true)
})
public class User {

    /** 角色：普通用户 / 管理员 */
    public enum Role {
        USER, EDITOR, MODERATOR,
        ADMIN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 登录名，唯一，最长 50 */
    @Column(nullable = false, length = 50, unique = true)
    private String username;

    /** BCrypt 哈希值，绝不明文存储。
     *
     * <p>飞书登录创建的账号没有密码，此字段存占位值
     * （以 {@code feishu:} 开头），PasswordHasher 永远匹配不上。
     */
    @Column(length = 100)
    private String passwordHash;

    /**
     * 飞书 user_id（关联键）。
     *
     * <p>飞书登录用户用这个字段和飞书身份绑定，为空表示是
     * 本地注册的账号（或尚未绑定飞书）。唯一索引保证
     * 一个飞书账号只绑一个本地账号。
     */
    @Column(name = "feishu_user_id", length = 64, unique = true)
    private String feishuUserId;

    /** 头像 URL（飞书登录时同步过来） */
    @Column(length = 500)
    private String avatarUrl;

    /** 显示名，可与 username 不同 */
    @Column(length = 100)
    private String displayName;

    /** 邮箱，可空（博客不需要邮箱也能用） */
    @Column(length = 100)
    private String email;

    /** 个人简介，可空 */
    @Column(length = 500)
    private String bio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.USER;

    /**
     * 是否启用。禁用 ≠ 删除：
     * 禁用后不能登录，但历史文章的作者信息还在。
     */
    @Column(nullable = false)
    private boolean enabled = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    /** JPA 要求有无参构造 */
    protected User() {}

    public User(String username, String passwordHash, String displayName) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    // ---- getters / setters ----

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getFeishuUserId() { return feishuUserId; }
    public void setFeishuUserId(String feishuUserId) { this.feishuUserId = feishuUserId; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
