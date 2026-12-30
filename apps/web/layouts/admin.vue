<template>
  <div class="admin-shell">
    <!--
      管理后台的侧边导航。
      单独一个 layout 而不是塞进 default.vue：管理台的导航结构
      （看板/用户/文章/评论）和前台（首页/关于/写文章）完全不同，
      混在一起会让 default.vue 里全是 if 分支。

      分组结构参考 admin.html 的 sidebar：概览 / 内容管理 / 用户与权限 / 系统，
      每组一个小标题 + 若干 nav-item，底部是当前登录用户卡片。
    -->
    <aside class="admin-side">
      <div class="admin-brand">
        <span class="brand-logo">N</span>
        <div>
          <div class="brand-name">Nebula 管理台</div>
          <div class="brand-sub">Admin Console</div>
        </div>
      </div>

      <nav class="admin-nav">
        <div class="nav-group">
          <div class="nav-group-label">概览</div>
          <NuxtLink to="/admin" class="admin-nav-item" exact>
            <span class="nav-icon">📊</span>
            <span>数据看板</span>
          </NuxtLink>
        </div>

        <div class="nav-group">
          <div class="nav-group-label">内容管理</div>
          <NuxtLink to="/admin/articles" class="admin-nav-item">
            <span class="nav-icon">📝</span>
            <span>文章管理</span>
          </NuxtLink>
          <NuxtLink to="/write" class="admin-nav-item">
            <span class="nav-icon">✍️</span>
            <span>写文章</span>
          </NuxtLink>
          <NuxtLink to="/admin/comments" class="admin-nav-item">
            <span class="nav-icon">💬</span>
            <span>评论管理</span>
          </NuxtLink>
          <NuxtLink to="/admin/categories" class="admin-nav-item"><span class="nav-icon">🗂️</span>分类管理</NuxtLink>
          <NuxtLink to="/admin/links" class="admin-nav-item"><span class="nav-icon">🔗</span>友链管理</NuxtLink>
          <NuxtLink to="/admin/trash" class="admin-nav-item">
            <span class="nav-icon">🗑️</span>
            <span>回收站</span>
          </NuxtLink>
        </div>

        <div class="nav-group">
          <div class="nav-group-label">用户与权限</div>
          <NuxtLink to="/admin/users" class="admin-nav-item">
            <span class="nav-icon">👥</span>
            <span>用户管理</span>
          </NuxtLink>
        </div>

        <div class="nav-group">
          <div class="nav-group-label">系统</div>
          <NuxtLink to="/about" class="admin-nav-item">
            <span class="nav-icon">⚙️</span>
            <span>关于与技术栈</span>
          </NuxtLink>
          <NuxtLink to="/" class="admin-nav-item">
            <span class="nav-icon">🏠</span>
            <span>回到博客前台</span>
          </NuxtLink>
        </div>
      </nav>

      <div class="admin-side-foot">
        <div class="user-chip">
          <span class="avatar">{{ avatarText }}</span>
          <div class="user-chip-body">
            <div class="u-name">{{ me?.displayName || me?.username || '未登录' }}</div>
            <div class="u-role">{{ me?.role === 'ADMIN' ? '管理员' : '用户' }}</div>
          </div>
        </div>
        <button class="btn btn-sm btn-ghost admin-logout" @click="onLogout">
          退出登录
        </button>
      </div>
    </aside>

    <div class="admin-main admin-canvas">
      <slot />
    </div>
  </div>
</template>

<script setup lang="ts">
const { user: me, logout } = useAuth()

/** 头像取名字首字，没登录就用问号 */
const avatarText = computed(() => {
  const name = me.value?.displayName || me.value?.username || ''
  return name ? name.slice(0, 1).toUpperCase() : '?'
})

async function onLogout() {
  await logout()
}
</script>

<style scoped>
.admin-shell {
  display: flex;
  min-height: calc(100vh - 64px);
  gap: 0;
}

.admin-side {
  width: 232px;
  flex-shrink: 0;
  border-right: 1px solid var(--color-border-light);
  background: var(--color-surface);
  display: flex;
  flex-direction: column;
  position: sticky;
  top: 0;
  align-self: flex-start;
  max-height: 100vh;
}

.admin-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 18px 16px 14px;
  border-bottom: 1px solid var(--color-border-light);
}

.brand-logo {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: linear-gradient(135deg, var(--color-purple), var(--color-blue));
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 15px;
  flex-shrink: 0;
}

.brand-name {
  font-size: 15px;
  font-weight: 700;
  letter-spacing: -0.25px;
  line-height: 1.2;
}

.brand-sub {
  font-size: 11px;
  color: var(--color-muted);
  margin-top: 1px;
}

.admin-nav {
  flex: 1;
  overflow-y: auto;
  padding: 4px 10px 12px;
}

.nav-group { margin-top: 14px; }
.nav-group:first-child { margin-top: 4px; }

.nav-group-label {
  font-size: 11px;
  font-weight: 600;
  color: var(--color-muted);
  letter-spacing: 0.5px;
  text-transform: uppercase;
  padding: 0 10px 6px;
}

.admin-nav-item {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 7px 10px;
  border-radius: 6px;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--color-muted);
  text-decoration: none;
  margin-bottom: 1px;
  transition: background 0.12s, color 0.12s;
  user-select: none;
}

.admin-nav-item:hover {
  background: var(--color-surface-2);
  color: var(--color-text);
  text-decoration: none;
}

.admin-nav-item.router-link-active {
  background: var(--color-surface-2);
  color: var(--color-text);
  font-weight: 600;
}

.nav-icon {
  width: 18px;
  text-align: center;
  font-size: 14px;
  flex-shrink: 0;
}

.admin-side-foot {
  border-top: 1px solid var(--color-border-light);
  padding: 10px;
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 7px 8px;
  border-radius: 8px;
}

.user-chip-body { min-width: 0; }

.u-name {
  font-size: 13px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.u-role { font-size: 11px; color: var(--color-muted); }

.admin-logout { width: 100%; margin-top: 8px; }

.admin-main {
  flex: 1;
  min-width: 0;
  padding: 28px 32px 48px;
}

/* 窄屏：侧边栏收成顶部横条，管理后台也要能在手机上看 */
@media (max-width: 860px) {
  .admin-shell {
    flex-direction: column;
    min-height: auto;
  }

  .admin-side {
    width: 100%;
    max-height: none;
    position: static;
    border-right: none;
    border-bottom: 1px solid var(--color-border);
    padding: 12px;
  }

  .admin-brand {
    padding-bottom: 12px;
    margin-bottom: 8px;
  }

  .admin-nav {
    display: flex;
    flex-direction: row;
    flex-wrap: wrap;
    gap: 4px;
    padding: 0;
    overflow: visible;
  }

  .nav-group {
    margin-top: 0;
    display: flex;
    align-items: center;
    gap: 4px;
  }

  .nav-group-label { display: none; }

  .admin-nav-item {
    padding: 7px 11px;
    margin-bottom: 0;
  }

  .admin-side-foot {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    padding-top: 10px;
  }

  .admin-logout { width: auto; margin-top: 0; }

  .admin-main {
    padding: 18px 14px 36px;
  }
}
</style>
