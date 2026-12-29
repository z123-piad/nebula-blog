package com.nebula.blog.article;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 文章实体。
 *
 * <p>设计要点：
 * <ul>
 *   <li>{@code slug} 是 URL 友好的唯一标识，比自增 ID 更适合做地址</li>
 *   <li>{@code status} 用枚举而非布尔，方便以后扩展「草稿/定时发布」</li>
 *   <li>标签用逗号分隔的字符串存，M1 阶段够用；M3 会拆成独立的关联表</li>
 * </ul>
 *
 * @author nebula
 */
@Entity
@Table(name = "articles", indexes = {
        @Index(name = "idx_articles_slug", columnList = "slug", unique = true),
        @Index(name = "idx_articles_status", columnList = "status"),
        @Index(name = "idx_articles_published_at", columnList = "publishedAt")
})
public class Article {

    /** 文章状态 */
    public enum Status {
        /** 草稿，不对前台展示 */
        DRAFT,
        /** 已发布 */
        PUBLISHED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** URL 友好的唯一标识，如 "hello-spring-boot-3" */
    @Column(nullable = false, unique = true, length = 200)
    private String slug;

    /** 标题 */
    @Column(nullable = false, length = 200)
    private String title;

    /** 摘要，用于列表页展示 */
    @Column(length = 500)
    private String summary;

    /** 正文，Markdown 格式 */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /** 标签，逗号分隔，如 "java,spring,后端" */
    @Column(length = 300)
    private String tags;

    /** 状态 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.DRAFT;

    /** 阅读量 */
    @Column(nullable = false)
    private Long viewCount = 0L;

    /** 创建时间 */
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** 更新时间 */
    @Column(nullable = false)
    private Instant updatedAt;

    /** 发布时间，草稿为 null */
    private Instant publishedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == Status.PUBLISHED && this.publishedAt == null) {
            this.publishedAt = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
        // 草稿转发布时，补上发布时间
        if (this.status == Status.PUBLISHED && this.publishedAt == null) {
            this.publishedAt = Instant.now();
        }
    }

    // ---- getters & setters ----

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }

    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public Long getViewCount() { return viewCount; }
    public void setViewCount(Long viewCount) { this.viewCount = viewCount; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
}
