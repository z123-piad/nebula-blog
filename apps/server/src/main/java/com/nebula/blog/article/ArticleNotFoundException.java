package com.nebula.blog.article;

/**
 * 业务异常。
 *
 * <p>统一用它替代到处抛 {@code RuntimeException}，这样全局异常处理器
 * 可以精确地把 404 / 409 映射成对应的 HTTP 状态码，而不是一律 500。
 *
 * @author nebula
 */
public class ArticleNotFoundException extends RuntimeException {

    public ArticleNotFoundException(String slug) {
        super("文章不存在: " + slug);
    }
}
