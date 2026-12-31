<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="admin-title">友链管理</h1>
        <p class="admin-sub">
          {{ links.length }} 个站点 · {{ links.filter(l=>l.status==='PENDING').length }} 待审核 · {{ links.filter(l=>l.status==='ACTIVE').length }} 已展示
        </p>
      </div>
      <div class="page-head-actions">
        <button class="btn btn-primary" @click="openCreate">➕ 新建友链</button>
        <button class="btn btn-ghost" :disabled="loading" @click="load">🔄 刷新</button>
      </div>
    </div>

    <div v-if="error" class="notice error">{{ error }}</div>
    <div v-if="notice" class="notice success">{{ notice }}</div>

    <!-- 状态筛选 -->
    <div class="tabs">
      <button
        v-for="t in statusTabs"
        :key="t.value"
        class="tab"
        :class="{ active: statusFilter === t.value }"
        @click="statusFilter = t.value"
      >
        {{ t.label }}（{{ countBy(t.value) }}）
      </button>
    </div>

    <div v-if="loading && !links.length" class="state">加载中…</div>
    <div v-else-if="filtered.length === 0" class="empty">
      <div class="empty-ico">🤝</div>
      <div class="empty-title">这个状态下没有友链</div>
      <div class="empty-desc">切换上方状态查看其他友链</div>
    </div>

    <div v-else class="table-wrap">
      <table class="data-table">
        <thead>
          <tr>
            <th>ID</th>
            <th>名称</th>
            <th>URL</th>
            <th>分组</th>
            <th>排序</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="l in filtered" :key="l.id">
            <td>{{ l.id }}</td>
            <td><strong>{{ l.name }}</strong></td>
            <td>
              <a :href="l.url" target="_blank" rel="noopener noreferrer" class="link-ellipsis">
                {{ l.url }}
              </a>
            </td>
            <td class="muted">{{ l.group || '-' }}</td>
            <td>{{ l.sort }}</td>
            <td>
              <span :class="statusClass(l.status)">{{ statusLabel(l.status) }}</span>
            </td>
            <td>
              <div class="row-actions">
                <button
                  v-if="l.status === 'PENDING'"
                  class="btn btn-sm btn-primary"
                  :disabled="busyId === l.id"
                  @click="approve(l)"
                >
                  通过
                </button>
                <button
                  v-if="l.status === 'PENDING'"
                  class="btn btn-sm"
                  :disabled="busyId === l.id"
                  @click="reject(l)"
                >
                  拒绝
                </button>
                <button class="btn btn-sm" :disabled="busyId === l.id" @click="openEdit(l)">
                  编辑
                </button>
                <button
                  class="btn btn-sm btn-danger"
                  :disabled="busyId === l.id"
                  @click="remove(l)"
                >
                  删除
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- 新建 / 编辑弹窗 -->
    <div v-if="modalOpen" class="modal-mask" @click.self="closeModal">
      <div class="modal">
        <h3>{{ editingId ? '编辑友链' : '新建友链' }}</h3>

        <label class="field">
          <span>名称 *</span>
          <input v-model="form.name" class="form-input" placeholder="站点名" maxlength="50" />
        </label>

        <label class="field">
          <span>URL *</span>
          <input
            v-model="form.url"
            class="form-input"
            placeholder="https://example.com"
            maxlength="300"
          />
        </label>

        <label class="field">
          <span>描述</span>
          <input
            v-model="form.description"
            class="form-input"
            placeholder="一句话介绍，可选"
            maxlength="200"
          />
        </label>

        <label class="field">
          <span>分组（如：技术 / 生活，可选）</span>
          <input v-model="form.group" class="form-input" placeholder="朋友们" maxlength="30" />
        </label>

        <label class="field">
          <span>排序（小的在前）</span>
          <input v-model.number="form.sort" class="form-input" type="number" min="0" max="9999" />
        </label>

        <label v-if="editingId" class="field">
          <span>状态</span>
          <select v-model="form.status" class="form-select">
            <option value="ACTIVE">已展示</option>
            <option value="PENDING">待审核</option>
            <option value="DISABLED">已禁用</option>
            <option value="BROKEN">已失效</option>
          </select>
        </label>
        <small v-else class="muted">新建后为「待审核」，审核通过才展示</small>

        <div class="modal-actions">
          <button class="btn btn-ghost" @click="closeModal">取消</button>
          <button class="btn btn-primary" :disabled="saving" @click="save">
            {{ saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { adminFriendLinksApi } from '~/composables/useApi'
import type { FriendLink, FriendLinkStatus } from '~/types/category'

useHead({ title: '友链管理' })

// 管理员页面：路由中间件在服务端就拦住非管理员
definePageMeta({ middleware: 'admin', layout: 'admin' })

const links = ref<FriendLink[]>([])
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const notice = ref('')
const busyId = ref<number | null>(null)

const statusFilter = ref<FriendLinkStatus | 'ALL'>('ALL')
const modalOpen = ref(false)
const editingId = ref<number | null>(null)
const form = ref({
  name: '',
  url: '',
  description: '',
  group: '',
  sort: 0,
  status: 'ACTIVE' as FriendLinkStatus
})

const statusTabs: { value: FriendLinkStatus | 'ALL'; label: string }[] = [
  { value: 'ALL', label: '全部' },
  { value: 'PENDING', label: '待审核' },
  { value: 'ACTIVE', label: '已展示' },
  { value: 'DISABLED', label: '已禁用' },
  { value: 'BROKEN', label: '已失效' }
]

const filtered = computed(() =>
  statusFilter.value === 'ALL'
    ? links.value
    : links.value.filter(l => l.status === statusFilter.value)
)

function countBy(s: FriendLinkStatus | 'ALL'): number {
  return s === 'ALL'
    ? links.value.length
    : links.value.filter(l => l.status === s).length
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    links.value = await adminFriendLinksApi.list()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}

function flash(msg: string) {
  notice.value = msg
  setTimeout(() => {
    if (notice.value === msg) notice.value = ''
  }, 3000)
}

function openCreate() {
  editingId.value = null
  form.value = {
    name: '',
    url: '',
    description: '',
    group: '',
    sort: 0,
    status: 'ACTIVE'
  }
  modalOpen.value = true
}

function openEdit(l: FriendLink) {
  editingId.value = l.id
  form.value = {
    name: l.name,
    url: l.url,
    description: l.description ?? '',
    group: l.group ?? '',
    sort: l.sort,
    status: l.status
  }
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
}

async function save() {
  const name = form.value.name.trim()
  const url = form.value.url.trim()

  if (!name) {
    error.value = '请填写名称'
    return
  }
  if (!url) {
    error.value = '请填写 URL'
    return
  }
  try {
    // 先验证是合法 URL，避免存进一堆乱数据
    new URL(url)
  } catch {
    error.value = 'URL 格式不正确（需要带 http/https）'
    return
  }

  saving.value = true
  error.value = ''
  try {
    const payload: Record<string, unknown> = {
      name,
      url,
      description: form.value.description.trim() || null,
      group: form.value.group.trim() || null,
      sort: form.value.sort ?? 0
    }

    if (editingId.value) {
      payload.status = form.value.status
      const updated = await adminFriendLinksApi.update(editingId.value, payload)
      links.value = links.value.map(x => (x.id === updated.id ? updated : x))
      flash(`已更新友链「${updated.name}」`)
    } else {
      // 新建一律待审核，服务端也会强制 PENDING
      const created = await adminFriendLinksApi.create(payload)
      links.value = [...links.value, created]
      flash(`已创建友链「${created.name}」（待审核）`)
    }
    closeModal()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败'
  } finally {
    saving.value = false
  }
}

async function approve(l: FriendLink) {
  busyId.value = l.id
  error.value = ''
  try {
    const updated = await adminFriendLinksApi.approve(l.id)
    links.value = links.value.map(x => (x.id === updated.id ? updated : x))
    flash(`已通过「${updated.name}」，现在前台可见`)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败'
  } finally {
    busyId.value = null
  }
}

async function reject(l: FriendLink) {
  busyId.value = l.id
  error.value = ''
  try {
    const updated = await adminFriendLinksApi.reject(l.id)
    links.value = links.value.map(x => (x.id === updated.id ? updated : x))
    flash(`已拒绝「${updated.name}」`)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败'
  } finally {
    busyId.value = null
  }
}

async function remove(l: FriendLink) {
  if (!confirm(`确定删除友链「${l.name}」？`)) return

  busyId.value = l.id
  error.value = ''
  try {
    await adminFriendLinksApi.remove(l.id)
    links.value = links.value.filter(x => x.id !== l.id)
    flash(`已删除友链「${l.name}」`)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '删除失败'
  } finally {
    busyId.value = null
  }
}

function statusLabel(s: FriendLinkStatus): string {
  const map: Record<FriendLinkStatus, string> = {
    PENDING: '待审核',
    ACTIVE: '已展示',
    DISABLED: '已禁用',
    BROKEN: '已失效'
  }
  return map[s] ?? s
}

function statusClass(s: FriendLinkStatus): string {
  const map: Record<FriendLinkStatus, string> = {
    PENDING: 'badge badge-warn',
    ACTIVE: 'badge badge-ok',
    DISABLED: 'badge',
    BROKEN: 'badge badge-error'
  }
  return map[s] ?? 'badge'
}

onMounted(load)
</script>

<style scoped>
.link-ellipsis {
  display: inline-block;
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: bottom;
}
</style>
