package com.nebula.blog.category;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 分类实体。
 *
 * <h3>为什么分类要单独建表，而标签还是逗号字符串</h3>
 *
 * <p>{@link com.nebula.blog.article.Article} 的标签目前是逗号分隔的字符串
 * （{@code tags} 列），那是 M1 阶段「够用就行」的取舍。分类不一样：
 *
 * <ul>
 *   <li>分类是<strong>有序、可管理</strong>的：要能改名、能排序、能看每类有多少篇</li>
 *   <li>分类数量少（几十个封顶），标签可能上百个</li>
 *   <li>分类要能单独访问（{@code /category/java}），标签只是筛选条件</li>
 * </ul>
 *
 * <p>所以分类做成独立表 + 独立管理页，标签继续留在文章表里。
 * 两边不互相迁就 —— 这是刻意的不对称。
 *
 * <h3>为什么文章和分类用 categoryId 而不是 @ManyToMany</h3>
 *
 * <p>和 {@code Article.authorId}、{@code Comment.articleId} 同一个理由：
 * 关联表要处理级联删除、懒加载、中间表维护。一个博客的文章-分类
 * 关系简单到「一篇文章一个分类」（见 {@code Article.categoryId}），
 * 用 id 存，删分类时文章的分类置空即可，不需要事务级联。
 *
 * <p>代价是「查某分类的文章」要多一次过滤 —— 但有索引，无所谓。
 *
 * @author nebula
 */
@Entity
@Table(name = "categories", indexes = {
        // 前台分类页按 slug 查，必须有唯一索引
        @Index(name = "idx_categories_slug", columnList = "slug", unique = true),
        // 按 sort 排序展示分类列表
        @Index(name = "idx_categories_sort", columnList = "sort")
})
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** URL 友好的唯一标识，如 "java" */
    @Column(nullable = false, unique = true, length = 100)
    private String slug;

    /** 显示名，如 "Java 生态" */
    @Column(nullable = false, length = 100)
    private String name;

    /** 描述，列表页副标题用，可空 */
    @Column(length = 300)
    private String description;

    /** 排序值，小的在前 */
    @Column(nullable = false)
    private Integer sort = 0;

    /** 创建时间 */
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    protected Category() {}

    public Category(String slug, String name, String description, Integer sort) {
        this.slug = slug;
        this.name = name;
        this.description = description;
        this.sort = sort;
    }

    // ---- getters & setters ----

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Integer getSort() { return sort; }
    public void setSort(Integer sort) { this.sort = sort; }

    public Instant getCreatedAt() { return createdAt; }
}
