package com.nebula.blog.category;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 创建 / 更新分类的请求体。
 *
 * <p>为什么不直接收 {@link Category} 实体：
 * <ul>
 *   <li>{@code id}、{@code createdAt} 不该由客户端决定</li>
 *   <li>避免批量赋值（mass assignment）</li>
 *   <li>校验规则和持久化解耦</li>
 * </ul>
 *
 * @param slug        URL 标识，小写字母数字和连字符
 * @param name        显示名
 * @param description 描述，可空
 * @param sort        排序值，小的在前，可空默认 0
 * @author nebula
 */
public record CategoryRequest(
        @NotBlank(message = "slug 不能为空")
        @Size(max = 100, message = "slug 最长 100 字符")
        String slug,

        @NotBlank(message = "分类名不能为空")
        @Size(max = 100, message = "分类名最长 100 字符")
        String name,

        @Size(max = 300, message = "描述最长 300 字符")
        String description,

        Integer sort
) {
    /**
     * 规范化 slug：转小写、空格转连字符、去掉非法字符。
     *
     * <p>和 {@code ArticleRequest.normalizeSlug} 是同一套规则 ——
     * 两个地方的 URL 生成规则必须一致，否则前台会出现
     * 「文章 slug 规范化了、分类 slug 没规范」的割裂。
     * 这里不抽公共类，等第三个用到时再抽（YAGNI）。
     */
    public static String normalizeSlug(String raw) {
        if (raw == null) return null;
        return raw.toLowerCase()
                .replaceAll("[^a-z0-9\\s-]", "")
                .replaceAll("[\\s-]+", "-")
                .replaceAll("^-|-$", "");
    }
}
