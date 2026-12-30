/**
 * 评论相关的类型定义。
 *
 * 和后端 CommentResponse 保持一致。
 *
 * @author nebula
 */

/** 单条评论（主评论或回复） */
export interface CommentItem {
  id: number
  /** 父评论 id，主评论为 null */
  review: 'PENDING' | 'APPROVED' | 'REJECTED'
  parentId: number | null
  authorId: number
  authorName: string
  /** 纯文本，不渲染 Markdown */
  content: string
  createdAt: string
  /** 回复列表。主评论可能有值；回复恒为空数组 */
  replies: CommentItem[]
}

/** 发表评论的请求体 */
export interface CommentPayload {
  content: string
  /** 回复的父评论 id，发主评论时不传 */
  parentId?: number
}
