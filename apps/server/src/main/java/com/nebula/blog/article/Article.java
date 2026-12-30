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
 *   <li>标签用逗号分隔的字符串存，M1 阶段够用；分类单独建表（{@link com.nebula.blog.category.Category}），
 *       文章只存 {@code categoryId} —— 刻意的不对称：分类要改名/排序/计数/单独访问，标签只是筛选条件</li>
 *   <li>{@code authorId} 只存 id 不存 {@code @ManyToOne} 关联 —— M2 只需要知道作者是谁，
 *       还不需要「查某个用户的所有文章」这种查询。加了关联就得处理懒加载、级联删除，
 *       M3 做评论时再一起考虑</li>
 * </ul>
 *
 * @author nebula
 */
@Entity
@Table(name = "articles", indexes = {
        @Index(name = "idx_articles_slug", columnList = "slug", unique = true),
        @Index(name = "idx_articles_status", columnList = "status"),
        @Index(name = "idx_articles_published_at", columnList = "publishedAt"),
        // 前台「分类页」要按 categoryId 过滤，必须有索引
        @Index(name = "idx_articles_category_id", columnList = "categoryId")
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

    /**
     * 作者 id（对应 users.id）。
     *
     * <p>故意用 {@code Long} 而不是 {@code @ManyToOne User}：
     * M2 只需要「这篇文章是谁写的」，不需要关联查询。
     * 用 id 存的好处是删除用户时不会触发级联删除，
     * 坏处是要自己保证 id 有效 —— {@code AdminUserService.delete}
     * 里已经挡住了「有文章的用户不能删」。
     */
    @Column
    private Long authorId;

    /**
     * 所属分类 id（对应 categories.id），可空。
     *
     * <p>为什么用 Long 而不是 {@code @ManyToOne Category}：和 {@code authorId}
     * 同一个理由 —— 分类不需要关联查询，只需要「这篇文章属于哪个分类」。
     * 加了关联就要处理懒加载和级联删除，而「删分类时文章怎么办」是另一个
     * 需要单独决策的问题（见 {@code CategoryService.delete}）。
     *
     * <p>可空：允许「未分类」，比强制每篇文章都有分类更现实。
     */
    @Column
    private Long categoryId;

    /** 创建时间 */
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** 更新时间 */
    @Column(nullable = false)
    private Instant updatedAt;

    /** 发布时间，草稿为 null */
    private Instant publishedAt;

    /**
     * 软删除时间，非空表示在回收站。
     *
     * <p>为什么软删除：设计文档要求回收站保留 30 天可恢复，
     * 硬删做不到。前台/搜索/分类计数一律过滤 {@code deletedAt IS NULL}，
     * 只有管理端回收站页能看到。
     */
    @Column
    private Instant deletedAt;

    @Column(length = 180)
    private String cover;
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(nullable = false)
    private boolean pinned;
    private Instant scheduledAt;

    public String getCover() { return cover; }
    public boolean isPinned() { return pinned; }
    public Instant getScheduledAt() { return scheduledAt; }
    public void schedule(Instant at) { scheduledAt = at; }
    public void configure(ArticleRequest req) {
        cover = req.cover();
        pinned = Boolean.TRUE.equals(req.pinned());
        scheduledAt = req.scheduledAt();
        if (scheduledAt != null) {
            if (!scheduledAt.isAfter(Instant.now())) throw new IllegalArgumentException("定时发布时间必须晚于当前时间");
            status = Status.DRAFT;
            publishedAt = null;
        }
    }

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

    public Long getAuthorId() { return authorId; }
    public void setAuthorId(Long authorId) { this.authorId = authorId; }

    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }

    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }

    /** 是否在回收站（软删除） */
    public boolean isDeleted() { return deletedAt != null; }
}
