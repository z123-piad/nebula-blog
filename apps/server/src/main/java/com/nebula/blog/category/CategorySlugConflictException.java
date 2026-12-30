package com.nebula.blog.category;

/**
 * 分类 slug 冲突。
 *
 * <p>和 {@code SlugConflictException}（文章）分开：
 * 两者虽然都是 409，但「哪个 slug 撞了」对用户的意义不同。
 * 合并成一个类会让 message 变成「slug 已存在: xxx」，
 * 用户分不清是文章还是分类的 slug 撞了。
 *
 * @author nebula
 */
public class CategorySlugConflictException extends RuntimeException {

    public CategorySlugConflictException(String slug) {
        super("分类 slug 已存在: " + slug);
    }
}
