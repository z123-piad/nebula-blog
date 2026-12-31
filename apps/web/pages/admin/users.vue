<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="admin-title">读者管理</h1>
        <p class="admin-sub">查看注册成员、调整角色或停用账号</p>
      </div>
      <button class="btn btn-ghost" :disabled="loading" @click="load">
        🔄 刷新
      </button>
    </div>

    <div class="stats-grid"><div class="stat-card" v-for="item in stats" :key="item.name"><div class="stat-card-title">{{item.name}}</div><div class="stat-card-value">{{item.value}}</div></div></div>
    <div class="table-filters"><input class="form-input" style="max-width:250px" v-model="keyword" placeholder="搜索用户名、昵称或邮箱"><select v-model="state" class="form-select"><option value="">全部状态</option><option value="enabled">正常</option><option value="disabled">已停用</option></select><span>共 {{visible.length}} 人</span></div>
    <div v-if="error" class="notice error">{{ error }}</div>
    <div v-if="notice" class="notice success">{{ notice }}</div>

    <div v-if="loading && !users.length" class="state">加载中…</div>
    <div v-else-if="!users.length" class="empty">
      <div class="empty-ico">👥</div>
      <div class="empty-title">还没有用户</div>
      <div class="empty-desc">注册后的用户会出现在这里</div>
    </div>

    <div v-else class="table-wrap">
      <table class="data-table">
        <thead>
          <tr>
            <th>ID</th>
            <th>用户名</th>
            <th>显示名</th>
            <th>角色</th>
            <th>状态</th>
            <th>注册时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="u in visible" :key="u.id">
            <td>{{ u.id }}</td>
            <td>
              <strong>{{ u.username }}</strong>
              <span v-if="u.id === me?.id" class="badge">我</span>
            </td>
            <td>{{ u.displayName }}</td>
            <td>
              <!-- 只有管理员能改别人的，自己的不能改（后端也会挡） -->
              <select
                v-if="u.id !== me?.id"
                class="form-select select-sm"
                :value="u.role"
                :disabled="busyId === u.id"
                @change="onRoleChange(u, $event)"
              >
                <option value="USER">普通用户</option>
                <option value="EDITOR">编辑</option>
                <option value="MODERATOR">评论审核员</option>
                <option value="ADMIN">管理员</option>
              </select>
              <span v-else class="badge">{{ roleLabel(u.role) }}</span>
            </td>
            <td>
              <span :class="u.enabled ? 'ok' : 'error'">
                {{ u.enabled ? '正常' : '已禁用' }}
              </span>
            </td>
            <td class="muted small">{{ formatDate(u.createdAt) }}</td>
            <td>
              <div class="row-actions">
                <button v-if="u.enabled" class="btn btn-sm" :disabled="busyId!==null" @click="sendMessage(u)">站内信</button>
                <button
                  v-if="u.id !== me?.id"
                  class="btn btn-sm"
                  :disabled="busyId === u.id"
                  @click="toggleEnabled(u)"
                >
                  {{ u.enabled ? '禁用' : '启用' }}
                </button>
                <button
                  v-if="u.id !== me?.id"
                  class="btn btn-sm btn-danger"
                  :disabled="busyId === u.id"
                  @click="remove(u)"
                >
                  删除
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { AuthUser } from '~/types/auth'

useHead({ title: '读者管理' })

// 管理员页面：路由中间件在服务端就拦住非管理员
definePageMeta({ middleware: 'admin', layout: 'admin' })

const { user: me } = useAuth()

const users = ref<AuthUser[]>([])
const keyword=ref(''),state=ref('')
const visible=computed(()=>users.value.filter(u=>(!state.value || u.enabled===(state.value==='enabled')) && [u.username,u.displayName,u.email].join(' ').toLowerCase().includes(keyword.value.trim().toLowerCase())))
const stats=computed(()=>[{name:'注册用户',value:users.value.length},{name:'普通读者',value:users.value.filter(u=>u.role==='USER').length},{name:'管理员',value:users.value.filter(u=>u.role==='ADMIN').length},{name:'已停用',value:users.value.filter(u=>!u.enabled).length}])
const loading = ref(false)
const error = ref('')
const notice = ref('')
/** 正在操作的用户 id，用于禁用按钮防重复点击 */
const busyId = ref<number | null>(null)

async function load() {
  loading.value = true
  error.value = ''
  try {
    const rows:AuthUser[]=[]
    for(let i=0;;i++){const page=await adminApi.users(i,100);rows.push(...page.content);if(page.last)break}
    users.value=rows
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}

async function sendMessage(u: AuthUser){
  const body=prompt(`给 ${u.displayName||u.username} 发送站内信（最多 500 字）`)?.trim()
  if(!body)return
  if(body.length>500){error.value='站内信最多 500 字';return}
  if(!confirm(`确认发给 ${u.username}？\n${body}`))return
  busyId.value=u.id;error.value=''
  try{const sent=await request<number>(`/api/admin/users/${u.id}/message`,{method:'POST',body:JSON.stringify({body})});if(sent===1)flash('站内信已发送');else error.value='账号不可用'}
  catch{error.value='发送失败'}finally{busyId.value=null}
}
function flash(msg: string) {
  notice.value = msg
  // 3 秒后自动消失，不用用户手动关
  setTimeout(() => {
    if (notice.value === msg) notice.value = ''
  }, 3000)
}

async function onRoleChange(u: AuthUser, ev: Event) {
  const role = (ev.target as HTMLSelectElement).value as AuthUser['role']
  if (role === u.role) return

  busyId.value = u.id
  error.value = ''
  try {
    const updated = await adminApi.changeRole(u.id, role)
    // 局部更新，不整页刷新 —— 用户不会看到列表闪一下
    users.value = users.value.map(x => (x.id === u.id ? updated : x))
    flash(`已把 ${u.username} 设为${roleLabel(role)}`)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败'
    // 失败要还原下拉框，否则界面显示的和实际不一致
    ev.target && ((ev.target as HTMLSelectElement).value = u.role)
  } finally {
    busyId.value = null
  }
}

async function toggleEnabled(u: AuthUser) {
  busyId.value = u.id
  error.value = ''
  try {
    const updated = await adminApi.changeEnabled(u.id, !u.enabled)
    users.value = users.value.map(x => (x.id === u.id ? updated : x))
    flash(updated.enabled
      ? `已启用 ${u.username}`
      : `已禁用 ${u.username}（该用户将无法登录）`)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败'
  } finally {
    busyId.value = null
  }
}

async function remove(u: AuthUser) {
  // 删除不可撤销，必须二次确认
  if (!confirm(`确定删除用户「${u.username}」？此操作不可恢复。`)) return

  busyId.value = u.id
  error.value = ''
  try {
    await adminApi.remove(u.id)
    users.value = users.value.filter(x => x.id !== u.id)
    flash(`已删除 ${u.username}`)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '删除失败'
  } finally {
    busyId.value = null
  }
}

function roleLabel(role: string) {
  return roleNames[role as AuthUser['role']] || role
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
