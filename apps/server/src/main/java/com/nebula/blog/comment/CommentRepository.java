package com.nebula.blog.comment;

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
}
