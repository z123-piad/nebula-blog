<template>
  <div class="page me-page">
    <h1 class="admin-title">个人中心</h1>
    <p class="admin-sub">管理你的资料、密码和文章</p>
    <p><NuxtLink class="btn" to="/library">我的阅读 · 收藏与历史</NuxtLink> <NuxtLink class="btn" to="/inbox">消息中心</NuxtLink></p>

    <!-- 未登录：先提示（登录态由客户端 restore 后才有，SSR 拿不到） -->
    <div v-if="!isLoggedIn" class="state">
      <p>请先登录后再访问个人中心</p>
      <NuxtLink to="/login?redirect=/me" class="btn btn-primary">
        去登录
      </NuxtLink>
    </div>

    <!-- 加载 / 错误状态 -->
    <div v-else-if="loadError" class="notice error">
      <p>{{ loadError }}</p>
      <button class="btn btn-primary" type="button" @click="loadProfile">重试</button>
    </div>

    <template v-else-if="profile">
      <!-- ===== 资料卡 ===== -->
      <section class="card me-card">
        <h2 class="me-card-title">基本资料</h2>

        <div v-if="profileMsg" class="notice" :class="profileMsgKind">
          {{ profileMsg }}
        </div>

        <form class="form" @submit.prevent="saveProfile">
          <div class="field">
            <label class="form-label" for="me-username">用户名</label>
            <input
              id="me-username"
              class="form-input"
              :value="profile.username"
              type="text"
              disabled
            >
            <p class="form-hint">登录名不可修改</p>
          </div>

          <div class="field">
            <label class="form-label" for="me-displayName">显示名</label>
            <input
              id="me-displayName"
              v-model="profileForm.displayName"
              class="form-input"
              type="text"
              maxlength="100"
              placeholder="展示在文章和评论旁边的名字"
            >
          </div>

          <div class="field">
            <label class="form-label" for="me-email">邮箱</label>
            <input
              id="me-email"
              v-model="profileForm.email"
              class="form-input"
              type="email"
              maxlength="100"
              placeholder="选填"
            >
          </div>

          <div class="field">
            <label class="form-label" for="me-bio">个人简介</label>
            <textarea
              id="me-bio"
              v-model="profileForm.bio"
              class="form-textarea"
              rows="3"
              maxlength="500"
              placeholder="选填，最多 500 字"
            />
            <p class="form-hint">{{ (profileForm.bio || '').length }}/500</p>
          </div>

          <div class="actions">
            <button
              class="btn btn-primary"
              type="submit"
              :disabled="profileSaving"
            >
              {{ profileSaving ? '保存中…' : '保存资料' }}
            </button>
            <button
              class="btn btn-ghost"
              type="button"
              :disabled="profileSaving"
              @click="resetProfileForm"
            >
              还原
            </button>
          </div>
        </form>
      </section>

      <!-- ===== 修改密码卡 ===== -->
      <section class="card me-card">
        <h2 class="me-card-title">修改密码</h2>

        <!-- 飞书登录的账号没有本地密码 -->
        <div v-if="isFeishuAccount" class="notice">
          该账号通过飞书登录，没有本地密码。请在飞书侧修改凭据。
        </div>

        <template v-else>
          <div v-if="pwdMsg" class="notice" :class="pwdMsgKind">
            {{ pwdMsg }}
          </div>

          <form class="form" @submit.prevent="changePassword">
            <div class="field">
              <label class="form-label" for="pwd-old">旧密码</label>
              <input
                id="pwd-old"
                v-model="pwdForm.oldPassword"
                class="form-input"
                type="password"
                autocomplete="current-password"
                required
              >
            </div>

            <div class="field">
              <label class="form-label" for="pwd-new">新密码</label>
              <input
                id="pwd-new"
                v-model="pwdForm.newPassword"
                class="form-input"
                type="password"
                autocomplete="new-password"
                minlength="8"
                required
                placeholder="至少 8 位"
              >
            </div>

            <div class="field">
              <label class="form-label" for="pwd-confirm">确认新密码</label>
              <input
                id="pwd-confirm"
                v-model="pwdForm.confirm"
                class="form-input"
                type="password"
                autocomplete="new-password"
                required
              >
            </div>

            <div class="actions">
              <button
                class="btn btn-primary"
                type="submit"
                :disabled="pwdSaving"
              >
                {{ pwdSaving ? '提交中…' : '修改密码' }}
              </button>
            </div>

            <p class="form-hint">
              修改后其他设备上的登录态会在 token 过期后失效
            </p>
          </form>
        </template>
      </section>

      <!-- ===== 我的文章 ===== -->
      <section class="card me-card">
        <div class="me-card-head">
          <h2 class="me-card-title">我的文章</h2>
          <NuxtLink to="/write" class="btn btn-sm">写文章</NuxtLink>
        </div>

        <div v-if="articlesError" class="notice error">
          <p>{{ articlesError }}</p>
          <button class="btn btn-primary" type="button" @click="loadArticles">
            重试
          </button>
        </div>

        <div v-else-if="articlesLoading" class="state">加载中…</div>

        <div v-else-if="articles.length === 0" class="empty">
          <p>还没有写过文章</p>
          <NuxtLink to="/write" class="btn btn-primary">去写第一篇</NuxtLink>
        </div>

        <template v-else>
          <ul class="me-articles">
            <li v-for="a in articles" :key="a.id" class="me-article">
              <div class="me-article-main">
                <NuxtLink :to="a.status === 'DRAFT' ? `/write?slug=${a.slug}` : `/article/${a.slug}`" class="me-article-title">
                  {{ a.title }}
                </NuxtLink>
                <div class="me-article-meta">
                  <span
                    class="badge"
                    :class="a.status === 'DRAFT' ? 'badge-warn' : 'badge-ok'"
                  >
                    {{ a.status === 'DRAFT' ? '草稿' : '已发布' }}
                  </span>
                  <span>{{ formatDate(a.updatedAt) }} 更新</span>
                  <span>{{ a.viewCount }} 次阅读</span>
                  <span v-if="a.tags.length">{{ a.tags.join(' / ') }}</span>
                </div>
              </div>
              <div class="me-article-ops">
                <NuxtLink :to="`/write?slug=${a.slug}`" class="btn btn-sm">
                  编辑
                </NuxtLink>
                <button
                  class="btn btn-sm btn-danger"
                  type="button"
                  :disabled="deletingSlug === a.slug"
                  @click="removeArticle(a)"
                >
                  {{ deletingSlug === a.slug ? '删除中…' : '删除' }}
                </button>
              </div>
            </li>
          </ul>

          <!-- 分页 -->
          <div v-if="articlesTotalPages > 1" class="me-pager">
            <button
              class="btn btn-sm"
              type="button"
              :disabled="articlesPage === 0 || articlesLoading"
              @click="gotoPage(articlesPage - 1)"
            >
              上一页
            </button>
            <span class="me-pager-info">
              {{ articlesPage + 1 }} / {{ articlesTotalPages }}
            </span>
            <button
              class="btn btn-sm"
              type="button"
              :disabled="articlesLast || articlesLoading"
              @click="gotoPage(articlesPage + 1)"
            >
              下一页
            </button>
          </div>
        </template>
      </section>
    </template>

    <div v-else class="state">加载中…</div>
  </div>
</template>

<script setup lang="ts">
useHead({ title: '个人中心' })

import type { ProfileResponse } from '~/types/me'
import type { ArticleSummary } from '~/types/article'
import { meApi, articlesApi } from '~/composables/useApi'

const { user, refresh, isLoggedIn } = useAuth()

const profile = ref<ProfileResponse | null>(null)
const loadError = ref('')

// ---- 资料表单 ----
const profileForm = reactive({
  displayName: '',
  email: '',
  bio: ''
})
const profileSaving = ref(false)
const profileMsg = ref('')
const profileMsgKind = ref<'success' | 'error'>('success')

// ---- 改密码表单 ----
const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirm: ''
})
const pwdSaving = ref(false)
const pwdMsg = ref('')
const pwdMsgKind = ref<'success' | 'error'>('success')

// ---- 我的文章 ----
const articles = ref<ArticleSummary[]>([])
const articlesLoading = ref(false)
const articlesError = ref('')
const articlesPage = ref(0)
const articlesTotalPages = ref(1)
const articlesLast = ref(false)
const deletingSlug = ref<string | null>(null)

/** 是否飞书登录账号：没有本地密码就不能改密码 */
const isFeishuAccount = computed(() => {
  // 后端 /api/me 不返回 passwordHash，前端拿不到直接证据。
  // 判定靠 username 前缀：飞书登录创建的账号是 feishu_<id>。
  const name = profile.value?.username || ''
  return name.startsWith('feishu_') || user.value?.username?.startsWith('feishu_') === true
})

onMounted(async () => {
  // 等 app.vue 的 restore() 把 localStorage 里的登录态读回来 ——
  // 它和这里的 onMounted 顺序不保证，所以显式等一帧。
  // 否则刷新页面时 isLoggedIn 还是 false，会误显示「请先登录」。
  await nextTick()
  if (!isLoggedIn.value) return
  loadProfile()
  loadArticles()
})

async function loadProfile() {
  loadError.value = ''
  try {
    profile.value = await meApi.profile()
    resetProfileForm()
  } catch (e) {
    loadError.value = e instanceof Error ? e.message : '加载资料失败'
  }
}

function resetProfileForm() {
  if (!profile.value) return
  profileForm.displayName = profile.value.displayName || ''
  profileForm.email = profile.value.email || ''
  profileForm.bio = profile.value.bio || ''
}

async function saveProfile() {
  profileMsg.value = ''
  profileSaving.value = true
  try {
    const updated = await meApi.updateProfile({
      displayName: profileForm.displayName.trim(),
      email: profileForm.email.trim(),
      bio: profileForm.bio.trim()
    })
    profile.value = updated
    resetProfileForm()
    profileMsgKind.value = 'success'
    profileMsg.value = '资料已保存'

    // 显示名改了，导航栏也要跟着变
    if (user.value) {
      // AuthUser.displayName 是必填 string，而 ProfileResponse 允许 null
      // （后端可以清空显示名）。这里把 null 折成用户名兜底。
      user.value = {
        ...user.value,
        displayName: updated.displayName || user.value.username
      }
      await refresh()
    }
  } catch (e) {
    profileMsgKind.value = 'error'
    profileMsg.value = e instanceof Error ? e.message : '保存失败'
  } finally {
    profileSaving.value = false
  }
}

async function changePassword() {
  pwdMsg.value = ''

  if (pwdForm.newPassword !== pwdForm.confirm) {
    pwdMsgKind.value = 'error'
    pwdMsg.value = '两次输入的新密码不一致'
    return
  }
  if (pwdForm.newPassword.length < 8) {
    pwdMsgKind.value = 'error'
    pwdMsg.value = '新密码至少 8 位'
    return
  }

  pwdSaving.value = true
  try {
    await meApi.changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    pwdForm.oldPassword = ''
    pwdForm.newPassword = ''
    pwdForm.confirm = ''
    pwdMsgKind.value = 'success'
    pwdMsg.value = '密码已修改'
  } catch (e) {
    pwdMsgKind.value = 'error'
    pwdMsg.value = e instanceof Error ? e.message : '修改失败'
  } finally {
    pwdSaving.value = false
  }
}

async function loadArticles() {
  articlesLoading.value = true
  articlesError.value = ''
  try {
    const res = await meApi.articles(articlesPage.value, 20)
    articles.value = res.content
    articlesTotalPages.value = Math.max(res.totalPages, 1)
    articlesLast.value = res.last
  } catch (e) {
    articlesError.value = e instanceof Error ? e.message : '加载文章失败'
  } finally {
    articlesLoading.value = false
  }
}

function gotoPage(page: number) {
  articlesPage.value = Math.max(0, page)
  loadArticles()
}

async function removeArticle(a: ArticleSummary) {
  const ok = window.confirm(
    `确定删除《${a.title}》吗？\n\n文章会移入回收站，评论将保留，可联系管理员恢复。`
  )
  if (!ok) return

  deletingSlug.value = a.slug
  try {
    // 管理员和作者本人都能删：后端 /api/articles/{slug} 的 DELETE
    // 已经做了「作者本人或管理员」的校验，这里不用区分身份。
    await articlesApi.remove(a.slug)

    // 删空当前页时自动回退一页，避免停在空白页
    if (articles.value.length === 1 && articlesPage.value > 0) {
      articlesPage.value -= 1
    }
    await loadArticles()
  } catch (e) {
    window.alert(e instanceof Error ? e.message : '删除失败')
  } finally {
    deletingSlug.value = null
  }
}

/** 格式化时间：只取日期，个人中心不需要精确到秒 */
function formatDate(iso: string | null): string {
  if (!iso) return '—'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return '—'
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}
</script>

<style scoped>
.me-page {
  max-width: 800px;
}

.me-card {
  margin-top: 20px;
}

.me-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 4px;
}

.me-card-title {
  font-size: 1.1rem;
  margin: 0 0 12px;
}

.me-card-head .me-card-title {
  margin-bottom: 0;
}

.me-articles {
  list-style: none;
  margin: 12px 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}

.me-article {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 0;
  border-bottom: 1px solid var(--color-border);
}

.me-article:last-child {
  border-bottom: none;
}

.me-article-main {
  min-width: 0;
}

.me-article-title {
  display: block;
  font-weight: 600;
  color: var(--color-text);
  text-decoration: none;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.me-article-title:hover {
  color: var(--color-accent);
}

.me-article-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 6px;
  font-size: 0.85rem;
  color: var(--color-muted);
}

.me-article-ops {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

.me-pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  margin-top: 16px;
}

.me-pager-info {
  font-size: 0.9rem;
  color: var(--color-muted);
}

@media (max-width: 600px) {
  .me-article {
    flex-direction: column;
    align-items: flex-start;
    gap: 10px;
  }

  .me-article-title {
    white-space: normal;
  }
}
</style>
