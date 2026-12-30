package com.nebula.blog.comment;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 评论实体。
 *
 * <h3>核心设计：两级评论（parentId 支持一层嵌套回复）</h3>
 *
 * <p>用 {@code parentId} 指向父评论，而不是无限递归的树。这样：
 * <ul>
 *   <li>查一层：{@code WHERE parentId IS NULL} 拿所有主评论
 *       再 {@code WHERE parentId IN (...)} 拿回复，两次查询搞定</li>
 *   <li>数据库不用递归查询（CTE），H2 / MySQL / PG 都好写</li>
 *   <li>UI 上「回复的回复」仍然归到最初那条下面，避免无限嵌套导致
 *       移动端排版崩掉</li>
 * </ul>
 *
 * <p>无限嵌套的树在真实博客里基本没人用 —— Reddit 有，但它是
 * 专门做讨论的。博客评论是轻量互动，一层够了。
 *
 * <h3>为什么用 Long 存 articleId 而不是 @ManyToOne</h3>
 *
 * <p>和 {@code Article.authorId} 同样的理由：M3 只需要
 * 「这条评论属于哪篇文章」，不需要关联查询文章。
 * 加了 {@code @ManyToOne} 就要处理懒加载、级联删除 ——
 * 而删文章时到底该不该级联删评论，是另一个需要单独决策的问题
 * （见 {@link CommentService#delete}）。
 *
 * <h3>为什么要冗余 authorName</h3>
 *
 * <p>评论列表要显示「谁写的」。如果每次查评论都 join users 表，
 * 一是慢，二是用户改名后历史评论的显示名会跟着变 ——
 * 而「这条评论是谁在什么时候写的」是一个历史事实，不该被改名影响。
 *
 * <p>代价：用户改名后，他的历史评论还是旧名字。
 * 对博客场景这是可以接受的（甚至更符合直觉）。
 *
 * @author nebula
 */
@Entity
@Table(name = "comments", indexes = {
        // 查文章的所有评论（主评论 + 回复）都要按 articleId 走这个索引
        @Index(name = "idx_comments_article_id", columnList = "articleId"),
        // 查「某文章的所有主评论」时，parentId IS NULL + articleId 一起过滤
        @Index(name = "idx_comments_parent_id", columnList = "parentId"),
        // 按作者查（用户中心、删除前校验）
        @Index(name = "idx_comments_author_id", columnList = "authorId")
})
public class Comment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 所属文章 id（对应 articles.id） */
    @Column(nullable = false)
    private Long articleId;

    /**
     * 父评论 id。null = 主评论。
     *
     * <p>只允许一层：回复的回复仍然指向最初那条主评论，
     * 见 {@link CommentService#reply} 的校验。
     */
    @Column
    private Long parentId;

    /** 评论者用户 id（对应 users.id） */
    @Column(nullable = false)
    private Long authorId;

    /**
     * 评论者的显示名（冗余）。
     *
     * <p>为什么冗余：见类注释。改名不影响历史评论。
     */
    @Column(nullable = false, length = 100)
    private String authorName;

    /**
     * 评论内容。
     *
     * <p>纯文本，不做 Markdown 渲染 —— 评论里的 Markdown 会被
     * 当成格式而不是内容，而且 {@code <script>} 之类需要额外转义。
     * 前端直接以文本渲染，天然免疫 XSS。
     */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** JPA 要求无参构造 */
    protected Comment() {}

    public Comment(Long articleId, Long parentId, Long authorId,
                   String authorName, String content) {
        this.articleId = articleId;
        this.parentId = parentId;
        this.authorId = authorId;
        this.authorName = authorName;
        this.content = content;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    // ---- getters & setters ----

    public enum Review { PENDING, APPROVED, REJECTED }
    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.ColumnDefault("'APPROVED'")
    @Column(nullable=false, length=20)
    private Review review = Review.APPROVED;
    public Review getReview() { return review; }
    public void setReview(Review value) { review = value; }

    public Long getId() { return id; }
    public Long getArticleId() { return articleId; }
    public void setArticleId(Long articleId) { this.articleId = articleId; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
    public Long getAuthorId() { return authorId; }
    public void setAuthorId(Long authorId) { this.authorId = authorId; }
    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public Instant getCreatedAt() { return createdAt; }
}
