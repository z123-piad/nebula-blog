package com.nebula.blog.article;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 文章仓储。
 *
 * <p>只暴露业务真正需要的查询方法，避免「把 JPA 当 ORM 全量暴露」的反模式。
 *
 * @author nebula
 */
@Repository
public interface ArticleRepository extends JpaRepository<Article, Long> {

    /** 按 slug 查找单篇文章（前台详情页用） */
    Optional<Article> findBySlugAndStatus(String slug, Article.Status status);

    /** 按 slug 查找（后台编辑用，草稿也能查到） */
    Optional<Article> findBySlug(String slug);

    /** slug 是否已存在（创建前校验） */
    boolean existsBySlug(String slug);

    /**
     * 分页查询已发布的文章。
     *
     * <p>用 JPQL 而不是 Spring Data 的方法名派生，因为要同时支持
     * 关键词搜索、标签过滤和分类过滤，方法名会变得不可读。
     *
     * <p>三个筛选参数都允许 null，null 表示不过滤。这样调用方
     * 不用为每种组合写一个查询方法（否则是 2³ = 8 个方法）。
     *
     * @param keyword    关键词，匹配标题或摘要，null 表示不过滤
     * @param tag        标签，null 表示不过滤
     * @param categoryId 分类 id，null 表示不过滤（含未分类）
     */
    @Query("""
            SELECT a FROM Article a
            WHERE a.status = com.nebula.blog.article.Article.Status.PUBLISHED
              AND (:keyword IS NULL
                   OR LOWER(a.title) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(a.summary) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:tag IS NULL OR LOWER(a.tags) LIKE LOWER(CONCAT('%', :tag, '%')))
              AND (:categoryId IS NULL OR a.categoryId = :categoryId)
            ORDER BY a.publishedAt DESC
            """)
    Page<Article> searchPublished(@Param("keyword") String keyword,
                                  @Param("tag") String tag,
                                  @Param("categoryId") Long categoryId,
                                  Pageable pageable);

    /**
     * 找时间更早的最近一篇已发布文章（上一篇）。
     *
     * <p>用 First...By 而不是 JPQL，因为这是简单查询，方法名可读。
     */
    Optional<Article> findFirstByStatusAndPublishedAtBeforeOrderByPublishedAtDesc(
            Article.Status status, java.time.Instant publishedAt);

    /**
     * 该用户是否写过文章（删用户前校验用）。
     *
     * <p>查全部状态而不只是已发布 —— 草稿也算「写了文章」，
     * 删了用户草稿就没了。
     */
    boolean existsByAuthorId(Long authorId);

    /**
     * 是否存在「没有作者」的文章。
     *
     * <p>M2 之前创建的文章 authorId 是 null，它们不属于任何人。
     * 删用户时不能把它们算到某个用户头上，
     * 所以要单独区分「这个用户的」和「无主的」。
     */
    boolean existsByAuthorIdIsNull();

    /**
     * 某个用户的文章数，用于删除前的提示。
     */
    long countByAuthorId(Long authorId);

    /**
     * 某分类下的文章数，用于删除分类前的校验。
     *
     * <p>查全部状态而不只是已发布 —— 草稿也算「挂在分类下」。
     * 只查已发布会出现「删了分类，草稿的 categoryId 悬空」的情况。
     *
     * @param categoryId 分类 id
     */
    long countByCategoryId(Long categoryId);

    /**
     * 按作者 id 分页查询（个人中心的「我的文章」用）。
     *
     * <p>不过滤状态 —— 作者要能看到自己的草稿。
     * 和 {@code searchPublished} 的区别就在这里。
     *
     * @param authorId 作者用户 id
     * @param pageable 分页参数
     */
    Page<Article> findByAuthorId(Long authorId, Pageable pageable);

    /**
     * 找时间更晚的最近一篇已发布文章（下一篇）。
     */
    Optional<Article> findFirstByStatusAndPublishedAtAfterOrderByPublishedAtAsc(
            Article.Status status, java.time.Instant publishedAt);

    /** 已发布文章数（数据看板用） */
    long countByStatus(Article.Status status);

    /**
     * 按状态分页查询（管理后台用，含草稿）。
     *
     * <p>和 {@code searchPublished} 的区别：不过滤状态、按 updatedAt 排序。
     * 草稿的 publishedAt 是 null，按它排序会乱，所以管理端用 updatedAt。
     *
     * @param status   文章状态
     * @param pageable 分页参数
     */
    Page<Article> findByStatus(Article.Status status, Pageable pageable);

    /**
     * 全站阅读量总和。
     *
     * <p>返回 {@code Long} 而不是 {@code long}：
     * 表为空时聚合查询返回 NULL，拆箱成 long 会 NPE。
     *
     * @return 总阅读量，无数据时为 null（调用方转 0）
     */
    @Query("SELECT COALESCE(SUM(a.viewCount), 0) FROM Article a")
    Long sumViewCount();

    /**
     * 指定时间之后发过文章的用户 id（去重）。
     *
     * <p>数据看板统计活跃用户用。
     *
     * @param since 起始时间
     * @return 用户 id 列表，无主文章（authorId 为 null）会被 JPA 自动排除
     */
    @Query("SELECT DISTINCT a.authorId FROM Article a "
            + "WHERE a.authorId IS NOT NULL AND a.createdAt >= :since")
    java.util.List<Long> findDistinctAuthorIdAfter(
            @Param("since") java.time.Instant since);
}
