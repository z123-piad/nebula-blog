<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="admin-title">数据看板</h1>
        <p class="admin-sub">站点全貌：内容、流量、互动一目了然</p>
      </div>
      <button class="btn btn-ghost" :disabled="loading" @click="load">
        🔄 刷新
      </button>
    </div>

    <div v-if="error" class="alert error">{{ error }}</div>

    <div v-if="loading && !data" class="state">加载中…</div>

    <template v-else-if="data">
      <!-- 核心指标：先给结论，再给细节 -->
      <div class="stat-grid">
        <div class="stat-card">
          <div class="stat-label">用户总数</div>
          <div class="stat-value">{{ data.userCount }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">文章总数</div>
          <div class="stat-value">{{ data.articleCount }}</div>
          <div class="stat-sub">
            已发布 <span class="ok">{{ data.publishedCount }}</span>
            · 草稿 <span class="muted">{{ data.draftCount }}</span>
          </div>
        </div>
        <div class="stat-card">
          <div class="stat-label">总阅读量</div>
          <div class="stat-value">{{ data.viewCount }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">评论总数</div>
          <div class="stat-value">{{ data.commentCount }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">近 7 天活跃用户</div>
          <div class="stat-value">{{ data.activeUsers }}</div>
          <div class="stat-sub">评论过或发过文章的去重人数</div>
        </div>
      </div>

      <div class="dash-columns">
        <!-- 热门文章 -->
        <section class="card dash-panel">
          <h2 class="dash-title">🔥 热门文章</h2>
          <div v-if="!data.topArticles.length" class="empty">
            <div class="empty-ico">📈</div>
            <div class="empty-title">还没有数据</div>
          </div>
          <ol v-else class="rank-list">
            <li v-for="(a, i) in data.topArticles" :key="a.slug" class="rank-item">
              <span class="rank-no">{{ i + 1 }}</span>
              <div class="rank-body">
                <NuxtLink :to="`/article/${a.slug}`" class="rank-title">{{ a.title }}</NuxtLink>
                <div class="muted small">
                  {{ a.viewCount }} 次阅读
                  <template v-if="a.publishedAt"> · {{ formatDate(a.publishedAt) }}</template>
                </div>
              </div>
            </li>
          </ol>
        </section>

        <!-- 最新评论 -->
        <section class="card dash-panel">
          <h2 class="dash-title">💬 最新评论</h2>
          <div v-if="!data.recentComments.length" class="empty">
            <div class="empty-ico">💬</div>
            <div class="empty-title">还没有评论</div>
          </div>
          <ul v-else class="rank-list">
            <li v-for="c in data.recentComments" :key="c.id" class="rank-item">
              <div class="rank-body">
                <div class="rank-title">
                  <strong>{{ c.authorName }}</strong>
                  <template v-if="c.articleTitle">
                    <span class="muted"> 评论了 </span>
                    <NuxtLink :to="`/article/${c.articleSlug}`">{{ c.articleTitle }}</NuxtLink>
                  </template>
                </div>
                <div class="rank-quote">{{ c.content }}</div>
                <div class="muted small">{{ formatDate(c.createdAt) }}</div>
              </div>
            </li>
          </ul>
          <NuxtLink to="/admin/comments" class="dash-more">查看全部评论 →</NuxtLink>
        </section>
      </div>

      <!-- 标签云 -->
      <section class="card dash-panel">
        <h2 class="dash-title">🏷️ 标签云</h2>
        <div v-if="!data.tagCloud.length" class="empty">
          <div class="empty-ico">🏷️</div>
          <div class="empty-title">还没有标签</div>
        </div>
        <div v-else class="tag-cloud">
          <NuxtLink
            v-for="t in data.tagCloud"
            :key="t.tag"
            :to="`/?tag=${encodeURIComponent(t.tag)}`"
            class="tag-cloud-item"
            :style="{ fontSize: tagSize(t.count) }"
            :title="`${t.tag} · ${t.count} 篇`"
          >
            {{ t.tag }}
            <span class="tag-cloud-count">{{ t.count }}</span>
          </NuxtLink>
        </div>
      </section>
    </template>
  </div>
</template>

<script setup lang="ts">
import type { Dashboard } from '~/types/admin'

useHead({ title: '数据看板' })
definePageMeta({ middleware: 'admin', layout: 'admin' })

const data = ref<Dashboard | null>(null)
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await dashboardApi.overview()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}

/**
 * 标签字号：按出现次数线性缩放。
 *
 * <p>不做复杂的对数映射 —— 博客的标签数量级本来就不大
 * （几十个标签、每个几篇），线性缩放视觉上就够了。
 * 上限 1.5rem 是避免出现一个巨大标签把布局撑歪。
 */
function tagSize(count: number) {
  const max = Math.max(...(data.value?.tagCloud.map(t => t.count) ?? [1]), 1)
  const ratio = count / max
  return `${(0.8 + ratio * 0.7).toFixed(2)}rem`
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
.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 14px;
  margin-bottom: 24px;
}

.stat-card {
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius);
  padding: 16px 18px;
}

.stat-label {
  font-size: 0.85rem;
  color: var(--color-muted);
  margin-bottom: 6px;
}

.stat-value {
  font-size: 1.75rem;
  font-weight: 600;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
}

.stat-sub {
  font-size: 0.8rem;
  color: var(--color-muted);
  margin-top: 4px;
}

.dash-columns {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
  gap: 14px;
  margin-bottom: 14px;
}

.dash-panel {
  padding: 18px 20px;
}

.dash-title {
  font-size: 1rem;
  margin: 0 0 14px;
}

.rank-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.rank-item {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}

.rank-no {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: var(--color-surface-2);
  color: var(--color-muted);
  font-size: 0.78rem;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
}

.rank-item:nth-child(-n+3) .rank-no {
  background: var(--color-accent);
  color: var(--color-on-accent);
}

.rank-body {
  min-width: 0;
}

.rank-title {
  display: block;
  color: var(--color-text);
  text-decoration: none;
  font-size: 0.94rem;
}

.rank-title:hover {
  color: var(--color-accent);
}

.rank-quote {
  font-size: 0.88rem;
  color: var(--color-muted);
  margin: 3px 0;
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
}

.dash-more {
  display: inline-block;
  margin-top: 14px;
  font-size: 0.88rem;
}

.tag-cloud {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 16px;
  align-items: baseline;
}

.tag-cloud-item {
  color: var(--color-text);
  text-decoration: none;
  line-height: 1.3;
  transition: color 0.15s;
}

.tag-cloud-item:hover {
  color: var(--color-accent);
}

.tag-cloud-count {
  font-size: 0.72rem;
  color: var(--color-muted);
  vertical-align: super;
  margin-left: 2px;
}
</style>
