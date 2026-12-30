package com.nebula.blog.comment;

import java.time.Instant;
import java.util.List;

/**
 * 管理后台看到的评论形态。
 *
 * <p>和前台 {@link CommentResponse} 的区别：
 * <ul>
 *   <li>带上了所属文章的 slug/标题 —— 跨文章看评论时要知道它在哪</li>
 *   <li>回复是**扁平**的 {@link ReplyItem} 列表，不做递归嵌套。
 *       前台的两级嵌套对读者友好，但管理页要的是「扫一眼」，
 *       嵌套反而让列表渲染变复杂</li>
 * </ul>
 *
 * @param id          评论 id
 * @param parentId    父评论 id（主评论为 null）
 * @param authorId    作者用户 id
 * @param authorName  作者显示名
 * @param content     内容
 * @param createdAt   发表时间
 * @param articleSlug 所属文章 slug（可能为 null —— 文章被删了）
 * @param articleTitle 所属文章标题
 * @param replies     回复列表（主评论才有，回复恒为空）
 * @author nebula
 */
public record AdminCommentResponse(
        Long id,
        Long parentId,
        Long authorId,
        String authorName,
        String content,
        Instant createdAt, Comment.Review review,
        String articleSlug,
        String articleTitle,
        List<ReplyItem> replies
) {

    /**
     * 组装一条管理后台评论。
     *
     * @param c       主评论实体
     * @param article 所属文章（可能为 null，文章已删）
     * @param replies 该主评论的回复
     */
    public static AdminCommentResponse from(Comment c,
                                            ArticleRef article,
                                            List<ReplyItem> replies) {
        return new AdminCommentResponse(
                c.getId(), c.getParentId(), c.getAuthorId(), c.getAuthorName(),
                c.getContent(), c.getCreatedAt(), c.getReview(),
                article == null ? null : article.slug(),
                article == null ? null : article.title(),
                replies == null ? List.of() : replies
        );
    }

    /** 文章引用（扁平，避免把整个 Article 塞进响应） */
    public record ArticleRef(Long id, String slug, String title) {
    }

    /** 回复条目 */
    public record ReplyItem(Long id, Long authorId, String authorName,
                            String content, Instant createdAt, Comment.Review review) {
    }
}
