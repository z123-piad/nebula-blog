package com.nebula.blog.article;

/**
 * slug 冲突异常。
 *
 * @author nebula
 */
public class SlugConflictException extends RuntimeException {

    public SlugConflictException(String slug) {
        super("slug 已存在: " + slug);
    }
}
