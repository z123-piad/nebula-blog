package com.nebula.blog.friendlink;

import java.time.Instant;

/**
 * 友链的对外表现形式。
 *
 * @param id          友链 id
 * @param name        站点名
 * @param url         站点地址
 * @param description 一句话描述，可空
 * @param group       分组名，可空
 * @param sort        排序值
 * @param status      审核状态
 * @param createdAt   创建时间
 * @author nebula
 */
public record FriendLinkResponse(
        Long id,
        String name,
        String url,
        String description,
        String group,
        Integer sort,
        FriendLink.Status status,
        Instant createdAt
) {

    public static FriendLinkResponse from(FriendLink f) {
        return new FriendLinkResponse(
                f.getId(), f.getName(), f.getUrl(), f.getDescription(),
                f.getGroup(), f.getSort(), f.getStatus(), f.getCreatedAt()
        );
    }
}
