package com.nebula.blog.article;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 创建 / 更新文章的请求体。
 *
 * <p>用独立的 DTO 而不是直接接收 {@link Article} 实体，原因：
 * <ul>
 *   <li>实体的 id、viewCount、createdAt 等字段不该由客户端决定</li>
 *   <li>避免「批量赋值」漏洞（mass assignment）</li>
 *   <li>校验规则和持久化模型解耦</li>
 * </ul>
 *
 * @param slug       URL 标识，只允许小写字母、数字和连字符
 * @param title      标题
 * @param summary    摘要
 * @param content    Markdown 正文
 * @param tags       标签，逗号分隔
 * @param categoryId 所属分类 id，可空（未分类）
 * @param status     状态
 * @author nebula
 */
public record ArticleRequest(
        @NotBlank(message = "slug 不能为空")
        @Size(max = 200, message = "slug 最长 200 字符")
        String slug,

        @NotBlank(message = "标题不能为空")
        @Size(max = 200, message = "标题最长 200 字符")
        String title,

        @Size(max = 500, message = "摘要最长 500 字符")
        String summary,

        @NotBlank(message = "正文不能为空")
        String content,

        @Size(max = 300, message = "标签最长 300 字符")
        String tags,

        Long categoryId,

        Article.Status status,
        @jakarta.validation.constraints.Pattern(regexp="/site-media/[0-9a-f-]{36}[.](png|jpg|webp)") String cover,
        Boolean pinned,
        java.time.Instant scheduledAt
) {
    /**
     * 规范化 slug：转小写，空格转连字符，去掉非法字符。
     *
     * <p>用户输入 "Hello World!" 会变成 "hello-world"。
     */
    public static String normalizeSlug(String raw) {
        if (raw == null) return null;
        return raw.toLowerCase()
                .replaceAll("[^a-z0-9\\s-]", "")
                .replaceAll("[\\s-]+", "-")
                .replaceAll("^-|-$", "");
    }
}
