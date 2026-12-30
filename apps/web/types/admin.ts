/**
 * 管理后台相关的类型定义。
 *
 * 和后端 admin 包下的 DTO 保持一致。
 * 这是前后端的「契约」——后端改了字段这里要同步改。
 *
 * @author nebula
 */
import type { ArticleStatus, Page } from '~/types/article'

/** 数据看板（对应后端 DashboardResponse） */
export interface Dashboard {
  userCount: number
  articleCount: number
  publishedCount: number
  draftCount: number
  commentCount: number
  viewCount: number
  /** 近 7 天活跃用户数（有评论或发过文章的去重人数） */
  activeUsers: number
  /** 阅读量最高的几篇 */
  topArticles: TopArticle[]
  /** 最新评论 */
  recentComments: RecentComment[]
  /** 标签云：出现次数最多的若干标签 */
  tagCloud: TagCount[]
}

/** 阅读量排行条目 */
export interface TopArticle {
  slug: string
  title: string
  viewCount: number
  publishedAt: string | null
}

/** 最新评论条目（评论管理页也会用到） */
export interface RecentComment {
  id: number
  authorName: string
  /** 内容已截断，完整内容去评论管理页看 */
  content: string
  articleSlug: string | null
  articleTitle: string | null
  createdAt: string
}

/** 标签统计 */
export interface TagCount {
  tag: string
  count: number
}

/** 管理后台的评论（对应后端 AdminCommentResponse） */
export interface AdminComment {
  id: number
  review: 'PENDING' | 'APPROVED' | 'REJECTED'
  parentId: number | null
  authorId: number
  authorName: string
  content: string
  createdAt: string
  /** 所属文章。文章被删时为 null */
  articleSlug: string | null
  articleTitle: string | null
  /** 回复是扁平列表，不做递归嵌套 */
  replies: AdminReply[]
}

/** 管理后台的回复条目 */
export interface AdminReply {
  review: 'PENDING' | 'APPROVED' | 'REJECTED'
  id: number
  authorId: number
  authorName: string
  content: string
  createdAt: string
}

/** 文章状态筛选：null = 全部 */
export type ArticleFilter = ArticleStatus | null

/** 文章管理用的分页结果 */
export type ArticlePage = Page<import('~/types/article').ArticleSummary>
