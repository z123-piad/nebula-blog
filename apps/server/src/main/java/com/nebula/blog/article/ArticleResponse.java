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
 * @param status      状态
 * @param viewCount   阅读量
 * @param createdAt   创建时间
 * @param updatedAt   更新时间
 * @param publishedAt 发布时间
 * @author nebula
 */
public record ArticleResponse(
        Long id,
        String slug,
        String title,
        String summary,
        String content,
        List<String> tags,
        Article.Status status,
        Long viewCount,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt
) {

    /**
     * 列表用的精简版本 —— 不带 content，减少传输体积。
     */
    public static ArticleResponse summaryOf(Article a) {
        return new ArticleResponse(
                a.getId(), a.getSlug(), a.getTitle(), a.getSummary(),
                null, splitTags(a.getTags()), a.getStatus(), a.getViewCount(),
                a.getCreatedAt(), a.getUpdatedAt(), a.getPublishedAt()
        );
    }

    /**
     * 详情用的完整版本。
     */
    public static ArticleResponse detailOf(Article a) {
        return new ArticleResponse(
                a.getId(), a.getSlug(), a.getTitle(), a.getSummary(),
                a.getContent(), splitTags(a.getTags()), a.getStatus(), a.getViewCount(),
                a.getCreatedAt(), a.getUpdatedAt(), a.getPublishedAt()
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
