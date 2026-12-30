package com.nebula.blog.comment;

import java.time.Instant;
import java.util.List;

/**
 * 评论的对外表现形式。
 *
 * <p>主评论带 {@code replies}，回复的 {@code replies} 恒为空数组 ——
 * 两级结构，回复不能再有回复。
 *
 * @param id          评论 id
 * @param parentId    父评论 id（主评论为 null）
 * @param authorId    作者用户 id
 * @param authorName  作者显示名
 * @param content     内容（纯文本）
 * @param createdAt   发表时间
 * @param replies     回复列表（只有主评论有，回复恒为空）
 * @author nebula
 */
public record CommentResponse(
        Long id,
        Long parentId,
        Long authorId,
        String authorName,
        String content,
        Instant createdAt, Comment.Review review,
        List<CommentResponse> replies
) {

    /** 回复的静态工厂 —— replies 传 null 时转成空数组 */
    public static CommentResponse of(Comment c, List<CommentResponse> replies) {
        return new CommentResponse(
                c.getId(), c.getParentId(), c.getAuthorId(), c.getAuthorName(),
                c.getContent(), c.getCreatedAt(), c.getReview(),
                replies == null ? List.of() : replies
        );
    }

    /** 单条评论（无回复） */
    public static CommentResponse of(Comment c) {
        return of(c, List.of());
    }
}
