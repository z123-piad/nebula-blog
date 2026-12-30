package com.nebula.blog.category;

/**
 * 分类不存在。
 *
 * <p>和 {@code ArticleNotFoundException} 分开：
 * 前端拿到 404 后的提示文案不同（「分类不存在」vs「文章不存在」），
 * 而且两类资源的恢复路径也不同 —— 分类不存在可以回列表，
 * 文章不存在通常是链接失效。
 *
 * @author nebula
 */
public class CategoryNotFoundException extends RuntimeException {

    public CategoryNotFoundException(String slug) {
        super("分类不存在: " + slug);
    }

    public CategoryNotFoundException(Long id) {
        super("分类不存在: id=" + id);
    }
}
