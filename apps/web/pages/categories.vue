<template>
  <div class="categories-page">
    <header class="page-head">
      <h1>🗂️ 分类</h1>
      <p class="muted">共 {{ categories.length }} 个分类</p>
    </header>

    <div v-if="pending" class="empty">加载中…</div>
    <div v-else-if="error" class="empty">加载失败：{{ error }}</div>
    <div v-else-if="categories.length === 0" class="empty">
      <div class="empty-ico">🗂️</div>
      <div class="empty-title">还没有分类</div>
      <div class="empty-desc">管理员在后台创建分类后会显示在这里</div>
    </div>

    <div v-else class="category-grid">
      <NuxtLink
        v-for="c in categories"
        :key="c.id"
        :to="`/category/${c.slug}`"
        class="category-card"
      >
        <div class="category-card-head">
          <span class="category-icon">📁</span>
          <span class="category-count">{{ c.articleCount ?? 0 }} 篇</span>
        </div>
        <h2>{{ c.name }}</h2>
        <p class="muted">{{ c.description || '暂无描述' }}</p>
      </NuxtLink>
    </div>
  </div>
</template>

<script setup lang="ts">
import { categoriesApi } from '~/composables/useApi'
import type { Category } from '~/types/category'

useHead({ title: '分类 - Nebula Blog' })

const categories = ref<Category[]>([])
const pending = ref(true)
const error = ref('')

onMounted(async () => {
  try {
    categories.value = await categoriesApi.list()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    pending.value = false
  }
})
</script>

<style scoped>
.categories-page {
  max-width: 960px;
  margin: 0 auto;
}

.page-head h1 {
  font-size: 28px;
  margin: 0 0 6px;
}

.category-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 14px;
  margin-top: 20px;
}

.category-card {
  display: block;
  padding: 18px 20px;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius);
  text-decoration: none;
  color: inherit;
  transition: transform 0.18s, box-shadow 0.18s;
}

.category-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 18px rgba(0, 0, 0, 0.08);
}

.category-card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}

.category-icon {
  font-size: 22px;
}

.category-count {
  font-size: 12px;
  color: var(--color-muted);
  background: var(--color-surface-2);
  padding: 2px 8px;
  border-radius: 999px;
}

.category-card h2 {
  font-size: 17px;
  margin: 0 0 6px;
}

.category-card p {
  font-size: 13px;
  margin: 0;
}
</style>
