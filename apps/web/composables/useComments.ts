/**
 * 评论数据管理。
 *
 * <h3>为什么单独一个 composable</h3>
 *
 * <p>评论区只在文章详情页用，但它有状态（列表、加载中、发表中、
 * 错误）和操作（发表、回复、删除）。散在组件里会让模板变臃肿，
 * 而且将来移动端要复用同一套逻辑。
 *
 * <h3>为什么列表不放 useFetch</h3>
 *
 * <p>文章详情用 {@code useFetch}（SSR 首屏），评论是登录态相关的
 * （删除按钮只对本人显示），而且发表后要立刻刷新。
 * 用 {@code useFetch} 的话，刷新要重新走 SSR 流程，不如直接调
 * {@code request()} 手动管理状态灵活。
 *
 * <p>代价：首屏评论要等客户端请求，会闪一下。
 * 对博客场景可接受 —— 评论不是首屏必需内容。
 *
 * @author nebula
 */
import { request } from '~/composables/useApi'
import type { CommentItem, CommentPayload } from '~/types/comment'

export function useComments(slug: Ref<string> | (() => string) | string) {
  const slugValue = computed(() =>
    typeof slug === 'function' ? slug() : typeof slug === 'string' ? slug : slug.value
  )
  const comments = useState<CommentItem[]>(`comments-${slugValue.value}`, () => [])
  const loading = useState<boolean>('comments-loading', () => false)
  const notice=ref('')
  const submitting = useState<boolean>('comments-submitting', () => false)
  const error = useState<string | null>('comments-error', () => null)

  /** 评论总数（含回复），用于标题显示 */
  const total = computed(() =>
    comments.value.reduce((n, c) => n + 1 + (c.replies?.length ?? 0), 0)
  )

  /** 拉取评论列表 */
  async function load() {
    if (!slugValue.value) return
    loading.value = true
    error.value = null
    try {
      comments.value = await request<CommentItem[]>(
        `/api/articles/${encodeURIComponent(slugValue.value)}/comments`
      )
    } catch (e) {
      // 404 说明文章不存在或未发布 —— 不算错误，评论区不显示
      const msg = e instanceof Error ? e.message : String(e)
      if (!msg.includes('404')) {
        error.value = msg
      }
      comments.value = []
    } finally {
      loading.value = false
    }
  }
  /**
   * 发表评论 / 回复。
   *
   * <p>成功后重新拉列表，而不是本地插入 ——
   * 本地插入要自己算 id、parentId、replies 结构，
   * 容易和后端不一致（比如时间格式、作者名）。
   * 重新拉一次最稳，代价是一次网络往返。
   *
   * @returns 是否成功
   */
  async function post(payload: CommentPayload): Promise<boolean> {
    submitting.value = true
    error.value = null
    try {
      notice.value=''
      const created=await request<CommentItem>(
        `/api/articles/${encodeURIComponent(slugValue.value)}/comments`,
        { method: 'POST', body: JSON.stringify(payload) }
      )
      await load()
      notice.value=created.review==='PENDING'?'评论已提交，审核通过后公开。':''
      return true
    } catch (e) {
      error.value = e instanceof Error ? e.message : String(e)
      return false
    } finally {
      submitting.value = false
    }
  }

  /**
   * 删除评论。
   *
   * <p>同样重新拉列表 —— 删主评论时后端会连带删回复，
   * 本地只删一条会导致回复残留。
   *
   * @returns 是否成功
   */
  async function remove(id: number): Promise<boolean> {
    error.value = null
    try {
      await request<void>(`/api/comments/${id}`, { method: 'DELETE' })
      await load()
      return true
    } catch (e) {
      error.value = e instanceof Error ? e.message : String(e)
      return false
    }
  }

  return {
    notice, comments,
    loading,
    submitting,
    error,
    total,
    load,
    post,
    remove
  }
}
