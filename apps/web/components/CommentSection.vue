<template>
  <section class="comments">
    <h2 class="comments-title">
      评论
      <span v-if="total > 0" class="comments-count">{{ total }}</span>
    </h2>

    <!-- 发表区 -->
    <div v-if="isLoggedIn" class="comment-form">
      <textarea
        v-model="draft"
        class="comment-input"
        :placeholder="replyTo ? `回复 @${replyTo.authorName}…` : '写下你的评论…'"
        rows="3"
        maxlength="2000"
        @keydown.ctrl.enter.prevent="submit"
        @keydown.meta.enter.prevent="submit"
      />
      <div class="comment-form-actions">
        <span class="comment-hint">Ctrl + Enter 发送</span>
        <div class="comment-form-buttons">
          <button
            v-if="replyTo"
            type="button"
            class="btn btn-ghost"
            @click="cancelReply"
          >
            取消回复
          </button>
          <button
            type="button"
            class="btn"
            :disabled="!canSubmit"
            @click="submit"
          >
            {{ submitting ? '发送中…' : replyTo ? '回复' : '发表评论' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 未登录提示 -->
    <div v-else class="comment-login-hint">
      <NuxtLink :to="`/login?redirect=${encodeURIComponent(route.fullPath)}`" class="btn">
        登录后参与评论
      </NuxtLink>
    </div>

    <!-- 错误 -->
    <p v-if="notice" role="status">{{notice}}</p>
    <p v-if="commentError" class="comment-error">{{ commentError }}</p>

    <!-- 列表 -->
    <div v-if="loading" class="state">加载评论中…</div>

    <div v-else-if="!comments.length" class="comment-empty">
      还没有评论，来抢沙发
    </div>

    <ul v-else class="comment-list">
      <li v-for="c in comments" :key="c.id" class="comment-item">
        <div class="comment-head">
          <span class="comment-author">{{ c.authorName }}</span>
          <time class="comment-time">{{ formatDate(c.createdAt) }}</time>
          <button
            v-if="canDelete(c)"
            type="button"
            class="comment-delete"
            @click="doDelete(c.id)"
          >
            删除
          </button>
        </div>
        <!-- 纯文本渲染，不做 Markdown —— 天然免疫 XSS -->
        <p class="comment-body">{{ c.content }}</p>
        <button
          v-if="isLoggedIn"
          type="button"
          class="comment-reply-btn"
          @click="startReply(c)"
        >
          回复
        </button>

        <!-- 回复 -->
        <ul v-if="c.replies?.length" class="comment-replies">
          <li v-for="r in c.replies" :key="r.id" class="comment-item">
            <div class="comment-head">
              <span class="comment-author">{{ r.authorName }}</span>
              <time class="comment-time">{{ formatDate(r.createdAt) }}</time>
              <button
                v-if="canDelete(r)"
                type="button"
                class="comment-delete"
                @click="doDelete(r.id)"
              >
                删除
              </button>
            </div>
            <p class="comment-body">{{ r.content }}</p>
            <button
              v-if="isLoggedIn"
              type="button"
              class="comment-reply-btn"
              @click="startReply(c)"
            >
              回复
            </button>
          </li>
        </ul>
      </li>
    </ul>
  </section>
</template>

<script setup lang="ts">
import { useComments } from '~/composables/useComments'
import { useAuth } from '~/composables/useAuth'
import type { CommentItem } from '~/types/comment'

const props = defineProps<{ slug: string }>()

const route = useRoute()
const { isLoggedIn, user } = useAuth()

const { notice, comments, loading, submitting, error: commentError, total, load, post, remove } =
  useComments(() => props.slug)

const draft = ref('')
/** 当前正在回复的主评论，null 表示发主评论 */
const replyTo = ref<CommentItem | null>(null)

const canSubmit = computed(() => draft.value.trim().length > 0 && !submitting.value)

// 挂载时拉评论 —— 不用 useFetch，理由见 useComments 注释
onMounted(() => {
  load()
})

// 切换文章时重新拉（同组件复用，slug 变了）
watch(() => props.slug, () => {
  replyTo.value = null
  draft.value = ''
  load()
})

function startReply(c: CommentItem) {
  replyTo.value = c
  // 滚到输入框，移动端键盘弹起后能看到
  nextTick(() => {
    document.querySelector('.comment-input')?.scrollIntoView({ behavior: 'smooth', block: 'center' })
  })
}

function cancelReply() {
  replyTo.value = null
}

async function submit() {
  if (!canSubmit.value) return
  const content = draft.value.trim()
  const payload = replyTo.value
    ? { content, parentId: replyTo.value.id }
    : { content }

  const ok = await post(payload)
  if (ok) {
    draft.value = ''
    replyTo.value = null
  }
}

async function doDelete(id: number) {
  if (!confirm('确定删除这条评论吗？')) return
  await remove(id)
}

/**
 * 能不能删这条评论。
 *
 * <p>和后端 {@code CommentService.delete} 的判断保持一致：
 * 作者本人 / 文章作者 / 管理员。这里只是「不显示按钮」的体验优化，
 * 真正的权限在后端 —— 前端判断可以被绕过。
 */
function canDelete(c: CommentItem): boolean {
  if (!isLoggedIn.value || !user.value) return false
  return (
    c.authorId === user.value.id ||
    user.value.role === 'ADMIN' ||
    // 文章作者：这里拿不到文章的 authorId（props 只有 slug），
    // 交给后端判断。前端只显示「自己的」和「管理员的」按钮。
    false
  )
}

function formatDate(iso: string): string {
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return ''
  return d.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}
</script>
