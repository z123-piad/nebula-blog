package com.nebula.blog.comment;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 评论仓储。
 *
 * <p>关键查询就三个：某文章的主评论、某评论的回复、删文章时清掉所有评论。
 *
 * @author nebula
 */
@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {
    @Query("SELECT c FROM Comment c WHERE c.articleId IN (SELECT a.id FROM Article a WHERE a.deletedAt IS NULL)")
    Page<Comment> findActiveComments(Pageable pageable);

    @Query("SELECT COUNT(c) FROM Comment c WHERE c.articleId IN (SELECT a.id FROM Article a WHERE a.deletedAt IS NULL)")
    long countActiveComments();

    /**
     * 某文章的所有主评论（parentId 为 null），按时间正序。
     *
     * <p>正序：先发的在上面，符合「一条主评论下面是它的回复」的阅读习惯。
     * 评论区和文章列表（倒序）故意不同 —— 文章是「最新在前」，
     * 评论是「时间顺序读」。
     */
    List<Comment> findByArticleIdAndParentIdIsNullOrderByCreatedAtAsc(Long articleId);

    /**
     * 某文章的所有回复，按时间正序。
     *
     * <p>一次查出来（不分组），在 service 里按 parentId 分组 ——
     * 比「每条主评论查一次回复」的 N+1 好。
     */
    List<Comment> findByArticleIdAndParentIdIsNotNullOrderByCreatedAtAsc(Long articleId);

    /** 某条评论是否存在（校验 parentId 指向的评论是否属于同一篇文章） */
    boolean existsByIdAndArticleId(Long id, Long articleId);

    /**
     * 删文章时清掉所有评论。
     *
     * <p>为什么要单独一条：文章的删除逻辑在 {@code ArticleService}，
     * 它不该依赖评论 service 的内部实现。用一条 JPQL 把清理做在
     * 数据层面，两边都简单。
     *
     * <p>{@code @Modifying} 是必须的 —— delete 查询不是 SELECT，
     * Spring Data 要求显式标注才能执行。
     */
    @Modifying
    @Query("DELETE FROM Comment c WHERE c.articleId = :articleId")
    void deleteByArticleId(@Param("articleId") Long articleId);

    /** 某用户是否评论过（删用户前校验用） */
    boolean existsByAuthorId(Long authorId);

    /** 某用户的文章评论数，用于删除前提示 */
    long countByAuthorId(Long authorId);

    /**
     * 指定时间之后评论过的用户 id（去重）。
     *
     * <p>数据看板统计活跃用户用。
     *
     * @param since 起始时间
     * @return 用户 id 列表，authorId 为 null 的评论会被排除
     */
    @Query("SELECT DISTINCT c.authorId FROM Comment c "
            + "WHERE c.authorId IS NOT NULL AND c.createdAt >= :since")
    java.util.List<Long> findDistinctAuthorIdAfter(
            @Param("since") java.time.Instant since);

    /**
     * 指定时间之后的评论数（数据看板用）。
     *
     * @param since 起始时间
     * @return 评论条数
     */
    @Query("SELECT COUNT(c) FROM Comment c WHERE c.createdAt >= :since")
    long countAfter(@Param("since") java.time.Instant since);

    /**
     * 分页查主评论（全站，不限文章）。
     *
     * <p>管理后台的「评论流」用：跨文章看最新评论。
     * 前台是按文章查（{@code findByArticleIdAndParentIdIsNullOrderByCreatedAtAsc}），
     * 这里不分文章，所以单独一条。
     */
    Page<Comment> findByParentIdIsNull(Pageable pageable);

    /**
     * 分页查某文章的主评论。
     *
     * <p>管理后台按文章筛选评论时用，带分页和排序。
     * 前台那条不分页、固定正序，是给评论区用的。
     */
    Page<Comment> findByArticleIdAndParentIdIsNull(Long articleId, Pageable pageable);

    /**
     * 一次性取出多条主评论的所有回复。
     *
     * <p>管理后台列表页避免 N+1：一页 20 条主评论，
     * 如果每条单独查一次回复就是 20 次往返。
     * 用 IN 一次查完，在内存里按 parentId 分组。
     *
     * @param rootIds 主评论 id 列表
     * @return 所有回复，顺序不保证（调用方自己分组）
     */
    @Query("SELECT c FROM Comment c WHERE c.parentId IN :rootIds ORDER BY c.createdAt ASC")
    List<Comment> findRepliesByRootIds(@Param("rootIds") List<Long> rootIds);
}
