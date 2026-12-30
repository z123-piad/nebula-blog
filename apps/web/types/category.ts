/**
 * 分类与友链的类型定义。
 *
 * <p>和后端的 {@code CategoryResponse} / {@code FriendLinkResponse}
 * 对齐 —— 字段名保持一致，不额外做映射。
 *
 * @author nebula
 */

/** 分类（带文章计数） */
export interface Category {
  id: number
  slug: string
  name: string
  description: string | null
  sort: number
  /** 已发布文章数（列表接口填充，详情接口可能为 null） */
  articleCount: number | null
  createdAt: string
}

/** 友链审核状态 */
export type FriendLinkStatus = 'PENDING' | 'ACTIVE' | 'DISABLED' | 'BROKEN'

/** 友链 */
export interface FriendLink {
  id: number
  name: string
  url: string
  description: string | null
  group: string | null
  sort: number
  status: FriendLinkStatus
  createdAt: string
}
