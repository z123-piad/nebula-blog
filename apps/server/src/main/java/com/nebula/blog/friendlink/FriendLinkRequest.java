package com.nebula.blog.friendlink;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 创建 / 更新友链的请求体。
 *
 * <p>为什么不直接收 {@link FriendLink} 实体：和 {@code CategoryRequest}
 * 同一个理由 —— {@code id}、{@code createdAt} 不该由客户端决定，
 * 避免批量赋值。
 *
 * @param name        站点名
 * @param url         站点地址
 * @param description 一句话描述，可空
 * @param group       分组名，可空
 * @param sort        排序值，可空默认 0
 * @param status      审核状态，可空默认 PENDING
 * @author nebula
 */
public record FriendLinkRequest(
        @NotBlank(message = "站点名不能为空")
        @Size(max = 100, message = "站点名最长 100 字符")
        String name,

        @NotBlank(message = "站点地址不能为空")
        @Size(max = 500, message = "地址最长 500 字符")
        @Pattern(regexp = "^https?://.+", message = "地址必须以 http:// 或 https:// 开头")
        String url,

        @Size(max = 300, message = "描述最长 300 字符")
        String description,

        @Size(max = 50, message = "分组名最长 50 字符")
        String group,

        Integer sort,

        FriendLink.Status status
) {
}
