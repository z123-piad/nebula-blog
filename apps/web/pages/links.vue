<template>
  <div class="links-page">
    <header class="links-head">
      <h1>🤝 朋友们</h1>
      <p class="muted">
        交换友链，认识更多写代码的人。<br />
        想交换友链？给下面的邮箱发一封邮件就行。
      </p>
    </header>

    <div v-if="pending" class="empty">加载中…</div>
    <div v-else-if="error" class="empty">加载失败：{{ error }}</div>
    <div v-else-if="groups.length === 0" class="empty">
      <div class="empty-ico">🤝</div>
      <div class="empty-title">暂时还没有友链</div>
      <div class="empty-desc">欢迎通过页面下方的方式申请交换友链</div>
    </div>

    <section v-for="g in groups" :key="g.name" class="link-group">
      <h2 class="link-group-title">{{ g.name }}</h2>
      <div class="link-grid">
        <a
          v-for="l in g.items"
          :key="l.id"
          :href="l.url"
          target="_blank"
          rel="noopener noreferrer"
          class="link-card"
        >
          <span class="link-avatar">{{ letter(l.name) }}</span>
          <div class="link-info">
            <strong>{{ l.name }}</strong>
            <span class="muted">{{ l.description || host(l.url) }}</span>
          </div>
        </a>
      </div>
    </section>

    <section class="own-site">
      <h2>本站友链信息</h2>
      <p>
        <strong>Nebula Blog</strong> —— 用最新技术栈从零搭建的个人博客<br />
        <code>{{ siteUrl }}</code>
      </p>
    </section>
  </div>
</template>

<script setup lang="ts">
import { friendLinksApi } from '~/composables/useApi'
import type { FriendLink } from '~/types/category'

useHead({ title: '友链 - Nebula Blog' })

const links = ref<FriendLink[]>([])
const pending = ref(true)
const error = ref('')

const siteUrl = 'https://www.houttuynia.cn'

/** 按 group 分组，无 group 的归到「朋友们」 */
const groups = computed(() => {
  const map = new Map<string, FriendLink[]>()
  for (const l of links.value) {
    const g = l.group || '朋友们'
    if (!map.has(g)) map.set(g, [])
    map.get(g)!.push(l)
  }
  return [...map.entries()].map(([name, items]) => ({ name, items }))
})

function letter(name: string): string {
  return name.trim().charAt(0).toUpperCase()
}

function host(url: string): string {
  try {
    return new URL(url).host
  } catch {
    return url
  }
}

onMounted(async () => {
  try {
    links.value = await friendLinksApi.list()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    pending.value = false
  }
})
</script>

<style scoped>
.links-page {
  max-width: 960px;
  margin: 0 auto;
}

.links-head {
  text-align: center;
  margin: 20px 0 30px;
}

.links-head h1 {
  font-size: 28px;
  margin: 0 0 8px;
}

.link-group {
  margin-bottom: 30px;
}

.link-group-title {
  font-size: 17px;
  margin: 0 0 12px;
  padding-bottom: 6px;
  border-bottom: 1px solid var(--color-border);
}

.link-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 12px;
}

.link-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius);
  text-decoration: none;
  color: inherit;
  transition: transform 0.18s, box-shadow 0.18s;
}

.link-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 18px rgba(0, 0, 0, 0.08);
}

.link-avatar {
  width: 40px;
  height: 40px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, var(--color-accent), #8b5cf6);
  color: #fff;
  font-weight: 700;
  border-radius: 10px;
}

.link-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.link-info strong {
  font-size: 14px;
}

.link-info span {
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.own-site {
  margin-top: 36px;
  padding: 18px 20px;
  background: var(--color-surface-2);
  border-radius: var(--radius);
}

.own-site h2 {
  font-size: 15px;
  margin: 0 0 8px;
}

.own-site p {
  margin: 0;
  font-size: 13px;
  line-height: 1.7;
}
</style>
