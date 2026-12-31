<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="admin-title">评论管理</h1>
        <p class="admin-sub">审核主评论和回复，拒绝后前台隐藏</p>
      </div>
      <button class="btn btn-ghost" :disabled="loading" @click="load">
        🔄 刷新
      </button>
    </div>

    <div v-if="error" class="notice error">{{ error }}</div>
    <div v-if="notice" class="notice success">{{ notice }}</div>

    <div v-if="loading && !comments.length" class="state">加载中…</div>
    <div v-else-if="!comments.length" class="empty">
      <div class="empty-ico">💬</div>
      <div class="empty-title">还没有评论</div>
      <div class="empty-desc">读者的评论会出现在这里</div>
    </div>

    <template v-else>
      <div class="cmt-list">
        <article v-for="c in comments" :key="c.id" class="card cmt-card">
          <header class="cmt-head">
            <div class="cmt-who">
              <ReviewActions :item="c" @changed="load" />
              <strong>{{ c.authorName }}</strong>
              <span class="muted small">{{ formatDate(c.createdAt) }}</span>
            </div>
            <button
              v-if="isAdmin" class="btn btn-sm btn-danger"
              :disabled="busyId === c.id"
              @click="remove(c)"
            >
              删除
            </button>
          </header>

          <p class="cmt-body">{{ c.content }}</p>

          <!-- 所属文章：点过去能看上下文。文章被删了就显示「已删除」 -->
          <div class="cmt-where muted small">
            <template v-if="c.articleSlug">
              评论于
              <NuxtLink :to="`/article/${c.articleSlug}`">{{ c.articleTitle }}</NuxtLink>
            </template>
            <template v-else>所属文章已删除</template>
          </div>

          <!-- 回复是扁平列表，缩进一级即可 -->
          <ul v-if="c.replies.length" class="cmt-replies">
            <li v-for="r in c.replies" :key="r.id" class="cmt-reply">
              <div class="cmt-reply-head">
                <ReviewActions :item="r" @changed="load" />
                <strong>{{ r.authorName }}</strong>
                <span class="muted small">{{ formatDate(r.createdAt) }}</span>
                <button
                  v-if="isAdmin" class="btn btn-sm btn-ghost cmt-reply-del"
                  :disabled="busyId === r.id"
                  @click="remove(c, r)"
                >
                  删除
                </button>
              </div>
              <p class="cmt-reply-body">{{ r.content }}</p>
            </li>
          </ul>
        </article>
      </div>

      <div v-if="totalPages > 1" class="pager">
        <button class="btn btn-sm" :disabled="page === 0 || loading" @click="go(page - 1)">
          ← 上一页
        </button>
        <span class="muted small">第 {{ page + 1 }} / {{ totalPages }} 页</span>
        <button
          class="btn btn-sm"
          :disabled="page >= totalPages - 1 || loading"
          @click="go(page + 1)"
        >
          下一页 →
        </button>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import type { AdminComment, AdminReply } from '~/types/admin'

useHead({ title: '评论管理' })
definePageMeta({ middleware: 'admin', layout: 'admin' })

const comments = ref<AdminComment[]>([])
const loading = ref(false)
const error = ref('')
const notice = ref('')
const {isAdmin}=useAuth()
const page = ref(0)
const totalPages = ref(0)
/** 正在删除的 id，防止连点 */
const busyId = ref<number | null>(null)

const PAGE_SIZE = 20

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await adminCommentsApi.list(page.value, PAGE_SIZE)
    comments.value = res.content
    totalPages.value = res.totalPages
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}

function go(p: number) {
  page.value = p
  load()
  if (import.meta.client) window.scrollTo({ top: 0, behavior: 'smooth' })
}

function flash(msg: string) {
  notice.value = msg
  setTimeout(() => {
    if (notice.value === msg) notice.value = ''
  }, 3000)
}

/**
 * 删除评论。
 *
 * <p>删主评论时后端会连带删掉它的回复，所以本地整条移除，
 * 不是只删一条 —— 否则回复会残留成孤儿。
 *
 * <p>传 reply 时只删那条回复，本地只移除那一个。
 */
async function remove(c: AdminComment, reply?: AdminReply) {
  const target = reply ?? { id: c.id, content: c.content }
  const who = reply ? '这条回复' : `「${c.authorName}」的评论`
  if (!confirm(`确定删除${who}？此操作不可恢复。`)) return

  busyId.value = target.id
  error.value = ''
  try {
    await commentApi.remove(target.id)
    if (reply) {
      comments.value = comments.value.map(x =>
        x.id === c.id
          ? { ...x, replies: x.replies.filter(r => r.id !== reply.id) }
          : x
      )
      flash('回复已删除')
    } else {
      comments.value = comments.value.filter(x => x.id !== c.id)
      flash('评论及其回复已删除')
    }
  } catch (e) {
    error.value = e instanceof Error ? e.message : '删除失败'
  } finally {
    busyId.value = null
  }
}

function formatDate(iso: string) {
  if (!iso) return '-'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return iso
  return d.toLocaleString('zh-CN', {
    year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit'
  })
}

onMounted(load)
</script>

<style scoped>
.cmt-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.cmt-card {
  padding: 16px 18px;
}

.cmt-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.cmt-who {
  display: flex;
  align-items: baseline;
  gap: 10px;
  flex-wrap: wrap;
  min-width: 0;
}

.cmt-body {
  margin: 0 0 8px;
  white-space: pre-wrap;
  word-break: break-word;
}

.cmt-where a {
  color: var(--color-accent);
}

.cmt-replies {
  list-style: none;
  margin: 12px 0 0;
  padding: 12px 0 0;
  border-top: 1px solid var(--color-border-light);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.cmt-reply {
  padding-left: 16px;
  border-left: 2px solid var(--color-border);
}

.cmt-reply-head {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 3px;
}

.cmt-reply-del {
  margin-left: auto;
}

.cmt-reply-body {
  margin: 0;
  font-size: 0.92rem;
  color: var(--color-muted);
  white-space: pre-wrap;
  word-break: break-word;
}

.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
  margin-top: 18px;
}
</style>
