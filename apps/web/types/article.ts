/**
 * 文章相关的类型定义。
 *
 * 和后端的 ArticleResponse 保持一致，但去掉了后端的内部字段。
 * 这是前后端的「契约」——后端改了字段这里要同步改。
 */

/** 文章状态 */
export type ArticleStatus = 'DRAFT' | 'PUBLISHED'

/** 列表项（不含正文） */
export interface ArticleSummary {
  id: number
  slug: string
  title: string
  summary: string | null
  tags: string[]
  status: ArticleStatus
  /** 作者用户 id，无主文章（M2 之前的历史数据）为 null */
  authorId: number | null
  /** 所属分类 id，未分类为 null */
  categoryId: number | null
  cover?: string | null
  pinned?: boolean
  scheduledAt?: string | null
  viewCount: number
  createdAt: string
  updatedAt: string
  publishedAt: string | null
  /** 软删除时间，正常文章为 null */
  deletedAt?: string | null
}

/** 详情（含正文） */
export interface ArticleDetail extends ArticleSummary {
  content: string
}

/** 分页响应 */
export interface Page<T> {
  content: T[]
  totalElements: number
  totalPages: number
  number: number
  size: number
  first: boolean
  last: boolean
}

/** 列表查询参数 */
export interface ArticleQuery {
  page?: number
  size?: number
  keyword?: string
  tag?: string
}
