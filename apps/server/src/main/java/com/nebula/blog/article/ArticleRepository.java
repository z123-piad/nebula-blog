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
     * 关键词搜索和标签过滤，方法名会变得不可读。
     *
     * @param keyword 关键词，匹配标题或摘要，null 表示不过滤
     * @param tag    标签，null 表示不过滤
     */
    @Query("""
            SELECT a FROM Article a
            WHERE a.status = com.nebula.blog.article.Article.Status.PUBLISHED
              AND (:keyword IS NULL
                   OR LOWER(a.title) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(a.summary) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:tag IS NULL OR LOWER(a.tags) LIKE LOWER(CONCAT('%', :tag, '%')))
            ORDER BY a.publishedAt DESC
            """)
    Page<Article> searchPublished(@Param("keyword") String keyword,
                                  @Param("tag") String tag,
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
     * 找时间更晚的最近一篇已发布文章（下一篇）。
     */
    Optional<Article> findFirstByStatusAndPublishedAtAfterOrderByPublishedAtAsc(
            Article.Status status, java.time.Instant publishedAt);
}
