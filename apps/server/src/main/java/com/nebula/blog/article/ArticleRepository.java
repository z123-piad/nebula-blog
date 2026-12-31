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

    /** 按 slug 查找单篇文章（前台详情页用，排除回收站） */
    @Query("SELECT a FROM Article a WHERE a.slug = :slug "
            + "AND a.status = :status AND a.deletedAt IS NULL")
    Optional<Article> findBySlugAndStatus(@Param("slug") String slug,
                                          @Param("status") Article.Status status);

    /** 按 slug 查找（后台编辑用，草稿也能查到；排除回收站） */
    @Query("SELECT a FROM Article a WHERE a.slug = :slug AND a.deletedAt IS NULL")
    Optional<Article> findBySlug(@Param("slug") String slug);

    /** slug 是否已存在（包含回收站，在永久删除前保留原地址） */
    boolean existsBySlug(String slug);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    java.util.List<Article> findByScheduledAtLessThanEqualAndDeletedAtIsNull(java.time.Instant now);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Article a where a.id in :ids and a.deletedAt is null order by a.id")
    java.util.List<Article> lockActive(@Param("ids") java.util.Set<Long> ids);

    Page<Article> findByDeletedAtIsNull(Pageable pageable);
    long countByDeletedAtIsNull();
    java.util.List<Article> findByStatusAndDeletedAtIsNull(Article.Status status);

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
              AND a.deletedAt IS NULL
              AND (CAST(:keyword AS string) IS NULL
                   OR LOWER(a.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                   OR LOWER(a.summary) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
              AND (CAST(:tag AS string) IS NULL OR LOWER(a.tags) LIKE LOWER(CONCAT('%', CAST(:tag AS string), '%')))
              AND (CAST(:categoryId AS long) IS NULL OR a.categoryId = :categoryId)
            ORDER BY a.pinned DESC, a.publishedAt DESC, a.id DESC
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
    /** 上一篇（排除回收站） */
    @Query("SELECT a FROM Article a WHERE a.status = :status "
            + "AND a.publishedAt < :publishedAt AND a.deletedAt IS NULL "
            + "ORDER BY a.publishedAt DESC")
    java.util.List<Article> findFirstByStatusAndPublishedAtBeforeOrderByPublishedAtDesc(
            @Param("status") Article.Status status,
            @Param("publishedAt") java.time.Instant publishedAt);

    /**
     * 该用户是否写过文章（删用户前校验用）。
     *
     * <p>查全部状态而不只是已发布 —— 草稿也算「写了文章」，
     * 删了用户草稿就没了。
     */
    /** 该用户是否写过文章（删用户前校验用；排除回收站） */
    boolean existsByAuthorIdAndDeletedAtIsNull(Long authorId);

    /**
     * 是否存在「没有作者」的文章（排除回收站）。
     *
     * <p>M2 之前创建的文章 authorId 是 null，它们不属于任何人。
     * 删用户时不能把它们算到某个用户头上，
     * 所以要单独区分「这个用户的」和「无主的」。
     */
    boolean existsByAuthorIdIsNullAndDeletedAtIsNull();

    /**
     * 某个用户的文章数，用于删除前的提示。
     */
    /** 某个用户的文章数（删除前提示；排除回收站） */
    long countByAuthorId(Long authorId);

    /**
     * 某分类下的文章数，用于删除分类前的校验。
     *
     * <p>查全部状态而不只是已发布 —— 草稿也算「挂在分类下」。
     * 只查已发布会出现「删了分类，草稿的 categoryId 悬空」的情况。
     *
     * @param categoryId 分类 id
     */
    /**
     * 某分类下的文章数（删除分类前的校验；排除回收站）。
     *
     * <p>查全部状态而不只是已发布 —— 草稿也算「挂在分类下」。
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
    /** 按作者 id 分页查询（个人中心「我的文章」；排除回收站） */
    @Query("SELECT a FROM Article a WHERE a.authorId = :authorId "
            + "AND a.deletedAt IS NULL ORDER BY a.updatedAt DESC")
    Page<Article> findByAuthorId(@Param("authorId") Long authorId, Pageable pageable);

    /**
     * 找时间更晚的最近一篇已发布文章（下一篇）。
     */
    /** 下一篇（排除回收站） */
    @Query("SELECT a FROM Article a WHERE a.status = :status "
            + "AND a.publishedAt > :publishedAt AND a.deletedAt IS NULL "
            + "ORDER BY a.publishedAt ASC")
    java.util.List<Article> findFirstByStatusAndPublishedAtAfterOrderByPublishedAtAsc(
            @Param("status") Article.Status status,
            @Param("publishedAt") java.time.Instant publishedAt);

    /** 已发布文章数（数据看板用） */
    /** 已发布文章数（数据看板用；排除回收站） */
    long countByStatusAndDeletedAtIsNull(Article.Status status);

    /**
     * 按状态分页查询（管理后台用，含草稿）。
     *
     * <p>和 {@code searchPublished} 的区别：按指定状态过滤，排序由调用方提供。
     * 草稿的 publishedAt 是 null，按它排序会乱，所以管理端用 updatedAt。
     *
     * @param status   文章状态
     * @param pageable 分页参数
     */
    /** 按状态分页查询（管理后台用，含草稿；排除回收站） */
    @Query("SELECT a FROM Article a WHERE a.status = :status "
            + "AND a.deletedAt IS NULL")
    Page<Article> findByStatus(@Param("status") Article.Status status, Pageable pageable);

    /**
     * 全站阅读量总和。
     *
     * <p>返回 {@code Long} 而不是 {@code long}：
     * 表为空时聚合查询返回 NULL，拆箱成 long 会 NPE。
     *
     * @return 总阅读量，无数据时为 null（调用方转 0）
     */
    @Query("SELECT COALESCE(SUM(a.viewCount), 0) FROM Article a "
            + "WHERE a.deletedAt IS NULL")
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
            + "WHERE a.authorId IS NOT NULL AND a.deletedAt IS NULL "
            + "AND a.createdAt >= :since")
    java.util.List<Long> findDistinctAuthorIdAfter(
            @Param("since") java.time.Instant since);

    // ---- 回收站（软删除） ----

    /** 回收站列表：按删除时间倒序 */
    @Query("SELECT a FROM Article a WHERE a.deletedAt IS NOT NULL "
            + "ORDER BY a.deletedAt DESC")
    Page<Article> findDeleted(Pageable pageable);


    /** 按 slug 查询回收站中的文章，供恢复和永久删除使用 */
    @Query("SELECT a FROM Article a WHERE a.slug = :slug AND a.deletedAt IS NOT NULL")
    java.util.Optional<Article> findDeletedBySlug(@Param("slug") String slug);
}
