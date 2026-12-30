package com.nebula.blog.comment;

/**
 * 评论不存在。
 *
 * <p>单独建类而不是复用 {@code ArticleNotFoundException} ——
 * 两者语义不同，前端的提示文案也不同（「评论已删除」vs「文章不存在」）。
 * 异常类的命名和语义要和状态码对齐，这是 M2 踩过的坑。
 *
 * @author nebula
 */
public class CommentNotFoundException extends RuntimeException {

    public CommentNotFoundException(Long id) {
        super("评论不存在或已被删除: " + id);
    }
}
