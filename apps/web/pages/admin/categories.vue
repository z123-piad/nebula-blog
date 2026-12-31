<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="admin-title">分类与标签</h1>
        <p class="admin-sub">增删改分类；分类下有文章时不允许删除</p>
      </div>
      <div class="page-head-actions">
        <button class="btn btn-primary" @click="openCreate">➕ 新建分类</button>
        <button class="btn btn-ghost" :disabled="loading" @click="load">🔄 刷新</button>
      </div>
    </div>

    <div v-if="error" class="notice error">{{ error }}</div>
    <div v-if="notice" class="notice success">{{ notice }}</div>

    <div class="taxonomy"><div style="min-width:0">
    <div v-if="loading && !categories.length" class="state">加载中…</div>
    <div v-else-if="!categories.length" class="empty">
      <div class="empty-ico">🗂️</div>
      <div class="empty-title">还没有分类</div>
      <div class="empty-desc">点右上角「新建分类」开始</div>
    </div>

    <div v-else class="table-wrap">
      <table class="data-table">
        <thead>
          <tr>
            <th>ID</th>
            <th>名称</th>
            <th>slug</th>
            <th>描述</th>
            <th>排序</th>
            <th>文章数</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="c in categories" :key="c.id">
            <td>{{ c.id }}</td>
            <td><strong>{{ c.name }}</strong></td>
            <td><code>{{ c.slug }}</code></td>
            <td class="muted">{{ c.description || '-' }}</td>
            <td>{{ c.sort }}</td>
            <td>
              <span class="badge">{{ c.articleCount ?? 0 }}</span>
            </td>
            <td>
              <div class="row-actions">
                <button class="btn btn-sm" :disabled="busyId === c.id" @click="openEdit(c)">
                  编辑
                </button>
                <button
                  class="btn btn-sm btn-danger"
                  :disabled="busyId === c.id"
                  @click="remove(c)"
                >
                  删除
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div></div><section class="card" style="padding:18px"><h2 style="font-size:17px">标签云</h2><input class="form-input" placeholder="搜索标签" v-model="filter"><p class="muted small">点击标签查看关联文章，含草稿</p><NuxtLink v-for="[name,count] in tags" :key="name" class="tag tag-blue" style="margin:4px" :style="{fontSize:Math.min(20,12+count)+'px'}" :to="{path:'/admin/articles',query:{tag:name}}">{{name}} · {{count}}</NuxtLink><p v-if="!tags.length">暂无匹配标签</p></section></div>

    <!-- 新建 / 编辑弹窗 -->
    <div v-if="modalOpen" class="modal-mask" @click.self="closeModal">
      <div class="modal">
        <h3>{{ editingId ? '编辑分类' : '新建分类' }}</h3>

        <label class="field">
          <span>名称 *</span>
          <input v-model="form.name" class="form-input" placeholder="如：技术" maxlength="50" />
        </label>

        <label class="field">
          <span>slug *（URL 用，小写字母/数字/中划线）</span>
          <input
            v-model="form.slug"
            class="form-input"
            placeholder="如：tech"
            maxlength="50"
            :disabled="!!editingId"
          />
          <small v-if="editingId" class="muted">slug 建成后不可改（URL 会失效）</small>
        </label>

        <label class="field">
          <span>描述</span>
          <textarea
            v-model="form.description"
            class="form-input"
            rows="2"
            maxlength="200"
            placeholder="可选"
          ></textarea>
        </label>

        <label class="field">
          <span>排序（小的在前）</span>
          <input v-model.number="form.sort" class="form-input" type="number" min="0" max="9999" />
        </label>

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
import { adminCategoriesApi } from '~/composables/useApi'
import type { Category } from '~/types/category'

useHead({ title: '分类与标签' })

// 管理员页面：路由中间件在服务端就拦住非管理员
definePageMeta({ middleware: 'admin', layout: 'admin' })

const filter=ref(''),allTags=ref<[string,number][]>([])
const tags=computed(()=>allTags.value.filter(([t])=>t.toLowerCase().includes(filter.value.toLowerCase())))
const categories = ref<Category[]>([])
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const notice = ref('')
/** 正在操作的分类 id，用于按钮防重复点击 */
const busyId = ref<number | null>(null)

const modalOpen = ref(false)
const editingId = ref<number | null>(null)
const form = ref({
  name: '',
  slug: '',
  description: '',
  sort: 0
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    categories.value = await adminCategoriesApi.list()
    allTags.value=tagCounts(await loadAdminInventory())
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
  form.value = { name: '', slug: '', description: '', sort: 0 }
  modalOpen.value = true
}

function openEdit(c: Category) {
  editingId.value = c.id
  form.value = {
    name: c.name,
    slug: c.slug,
    description: c.description ?? '',
    sort: c.sort
  }
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
}

async function save() {
  const name = form.value.name.trim()
  const slug = form.value.slug.trim()

  if (!name) {
    error.value = '请填写名称'
    return
  }
  if (!slug) {
    error.value = '请填写 slug'
    return
  }
  if (!/^[a-z0-9-]+$/.test(slug)) {
    error.value = 'slug 只能用小写字母、数字和中划线'
    return
  }

  saving.value = true
  error.value = ''
  try {
    const payload = {
      name,
      slug,
      description: form.value.description.trim() || null,
      sort: form.value.sort ?? 0
    }

    if (editingId.value) {
      const updated = await adminCategoriesApi.update(editingId.value, payload)
      categories.value = categories.value.map(x => (x.id === updated.id ? updated : x))
      flash(`已更新分类「${updated.name}」`)
    } else {
      const created = await adminCategoriesApi.create(payload)
      categories.value = [...categories.value, created].sort((a, b) => a.sort - b.sort)
      flash(`已创建分类「${created.name}」`)
    }
    closeModal()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败'
  } finally {
    saving.value = false
  }
}

async function remove(c: Category) {
  // 删除不可撤销，必须二次确认
  if (!confirm(`确定删除分类「${c.name}」？`)) return

  busyId.value = c.id
  error.value = ''
  try {
    await adminCategoriesApi.remove(c.id)
    categories.value = categories.value.filter(x => x.id !== c.id)
    flash(`已删除分类「${c.name}」`)
  } catch (e) {
    // 后端会在分类下还有文章时拒绝删除，把原因带出来
    error.value = e instanceof Error ? e.message : '删除失败'
  } finally {
    busyId.value = null
  }
}

onMounted(load)
</script>

<style scoped>.taxonomy{display:grid;grid-template-columns:minmax(0,2fr) minmax(220px,1fr);gap:16px;align-items:start}@media(max-width:1100px){.taxonomy{grid-template-columns:1fr}}</style>
