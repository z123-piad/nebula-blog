package com.nebula.blog.article;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * 文章的对外表现形式（响应体）。
 *
 * <p>和实体分离的原因同 {@link ArticleRequest}：响应给前端的字段
 * 是「契约」，不应该因为内部实体加了个字段就自动暴露出去。
 *
 * @param id          主键
 * @param slug        URL 标识
 * @param title       标题
 * @param summary     摘要
 * @param content     正文（列表接口不返回，详情接口返回）
 * @param tags        标签数组（实体里是逗号分隔字符串，这里拆开）
 * @param categoryId  所属分类 id（未分类为 null）
 * @param status      状态
 * @param authorId    作者用户 id（无主文章为 null）
 * @param viewCount   阅读量
 * @param createdAt   创建时间
 * @param updatedAt   更新时间
 * @param publishedAt 发布时间
 * @param deletedAt   软删除时间（回收站用；正常文章为 null）
 * @author nebula
 */
public record ArticleResponse(
        Long id,
        String slug,
        String title,
        String summary,
        String content,
        List<String> tags,
        Long categoryId,
        Article.Status status,
        Long authorId,
        Long viewCount,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt,
        Instant deletedAt, String cover, boolean pinned, Instant scheduledAt
) {

    /**
     * 列表用的精简版本 —— 不带 content，减少传输体积。
     */
    public static ArticleResponse summaryOf(Article a) {
        return base(a, null);
    }

    /**
     * 详情用的完整版本。
     */
    public static ArticleResponse detailOf(Article a) {
        return base(a, a.getContent());
    }

    private static ArticleResponse base(Article a, String content) {
        return new ArticleResponse(
                a.getId(), a.getSlug(), a.getTitle(), a.getSummary(),
                content, splitTags(a.getTags()), a.getCategoryId(),
                a.getStatus(), a.getAuthorId(),
                a.getViewCount(), a.getCreatedAt(), a.getUpdatedAt(), a.getPublishedAt(),
                a.getDeletedAt(), a.getCover(), a.isPinned(), a.getScheduledAt()
        );
    }

    /**
     * 把逗号分隔的标签字符串拆成数组，顺便去掉空白项。
     */
    private static List<String> splitTags(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
