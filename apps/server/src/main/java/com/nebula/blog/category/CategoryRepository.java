package com.nebula.blog.category;

import com.nebula.blog.article.Article;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 分类仓储。
 *
 * <p>{@link #countBySlug} 用于「查分类下有多少篇文章」——
 * 这是前台侧栏分类列表的必备数据，不能让前端自己去数。
 *
 * @author nebula
 */
@Repository
public interface CategoryRepository extends JpaRepository<Category, Long> {

    /** 按 slug 查找（前台分类页、创建前查重） */
    Optional<Category> findBySlug(String slug);

    /** slug 是否已存在（创建前校验） */
    boolean existsBySlug(String slug);

    /** 按排序值升序返回全部分类（前台列表用） */
    List<Category> findAllByOrderBySortAsc();

    /**
     * 某分类下的已发布文章数。
     *
     * <p>只数已发布 —— 草稿不该出现在前台的分类计数里，
     * 否则用户点进去会看到空列表，以为是 bug。
     *
     * <p>枚举比较直接写 {@code :status} 参数而不是在字符串里拼
     * {@code Article.Status.PUBLISHED}：JPQL 里内嵌类的枚举常量
     * 各方言解析不一致（H2 认全名，MySQL 要求外键式路径），
     * 而 {@code EnumType.STRING} 存的是枚举名，参数绑定最稳。
     *
     * @param categoryId 分类 id
     * @return 已发布文章数
     */
    @Query("SELECT COUNT(a) FROM Article a "
            + "WHERE a.categoryId = :categoryId AND a.deletedAt IS NULL AND a.status = :status")
    long countPublishedByCategoryId(@Param("categoryId") Long categoryId,
                                    @Param("status") Article.Status status);

    /**
     * 各分类的已发布文章数（前台分类列表一次查完，避免 N+1）。
     *
     * @return {@code [categoryId, count]} 二元组列表
     */
    @Query("SELECT a.categoryId, COUNT(a) FROM Article a "
            + "WHERE a.categoryId IS NOT NULL AND a.deletedAt IS NULL AND a.status = :status "
            + "GROUP BY a.categoryId")
    List<Object[]> countPublishedGroupByCategoryId(@Param("status") Article.Status status);
}
