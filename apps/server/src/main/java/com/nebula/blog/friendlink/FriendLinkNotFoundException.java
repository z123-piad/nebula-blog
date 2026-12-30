package com.nebula.blog.friendlink;

/**
 * 友链不存在。
 *
 * @author nebula
 */
public class FriendLinkNotFoundException extends RuntimeException {

    public FriendLinkNotFoundException(Long id) {
        super("友链不存在: id=" + id);
    }
}
