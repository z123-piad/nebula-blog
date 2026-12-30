package com.nebula.blog.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 发表评论的请求体。
 *
 * <p>{@code parentId} 可空 —— null 表示主评论，非空表示回复。
 *
 * @param content  评论内容，纯文本，1-2000 字
 * @param parentId 父评论 id，可空
 * @author nebula
 */
public record CommentRequest(
        @NotBlank(message = "评论内容不能为空")
        @Size(max = 2000, message = "评论最多 2000 字")
        String content,

        Long parentId
) {
}
