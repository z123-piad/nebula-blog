package com.nebula.blog.category;

import java.time.Instant;

/**
 * 分类的对外表现形式。
 *
 * <p>{@code articleCount} 是「该分类下已发布文章数」——
 * 前台侧栏和分类列表都要显示这个数字，不能让前端自己去数
 * （那会变成 N+1，而且草稿计数口径不一致）。
 *
 * @param id           分类 id
 * @param slug         URL 标识
 * @param name         显示名
 * @param description  描述，可空
 * @param sort         排序值
 * @param articleCount 已发布文章数（列表接口填充，详情接口可为 null）
 * @param createdAt    创建时间
 * @author nebula
 */
public record CategoryResponse(
        Long id,
        String slug,
        String name,
        String description,
        Integer sort,
        Long articleCount,
        Instant createdAt
) {

    /** 不带计数的转换（详情 / 创建 / 更新返回） */
    public static CategoryResponse from(Category c) {
        return new CategoryResponse(
                c.getId(), c.getSlug(), c.getName(), c.getDescription(),
                c.getSort(), null, c.getCreatedAt()
        );
    }

    /** 带计数的转换（列表接口用） */
    public static CategoryResponse from(Category c, long articleCount) {
        return new CategoryResponse(
                c.getId(), c.getSlug(), c.getName(), c.getDescription(),
                c.getSort(), articleCount, c.getCreatedAt()
        );
    }
}
