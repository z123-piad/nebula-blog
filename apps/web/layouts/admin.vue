<template>
  <div class="admin-shell" @keydown.esc="drawer=false; inbox=false">
    <button class="hamb btn" aria-label="展开后台菜单" :aria-expanded="drawer" @click="drawer=!drawer">☰ 管理控制台</button>
    <button v-if="drawer" class="veil" aria-label="关闭菜单" @click="drawer=false" />
    <aside :class="{shown:drawer}">
      <NuxtLink class="brand" to="/admin"><img src="/nebula-192.png" width="34" height="34" alt=""><div>Nebula Blog<small>管理控制台</small></div></NuxtLink>
      <nav><section v-for="group in groups" :key="group.title">
        <h2>{{group.title}}</h2>
        <template v-for="item in group.items" :key="item.label">
          <NuxtLink v-if="item.path" :to="item.path" class="entry"><span>{{item.icon}}</span>{{item.label}}<b v-if="item.path==='/admin/links' && pending">{{pending}}</b></NuxtLink>
          <button v-else class="entry" @click="drawer=false;inbox=true"><span>{{item.icon}}</span>消息中心<b v-if="unread">{{unread}}</b></button>
        </template>
      </section></nav>
      <footer><div class="identity"><span class="avatar">{{name.slice(0,1)}}</span><div>{{name}}<small>{{roleNames[user?.role || 'USER']}}</small></div></div><div class="footlinks"><NuxtLink to="/">↗ 前台</NuxtLink><button @click="logout()">退出登录</button></div></footer>
    </aside>
    <main><div class="workspace" :class="{wide:route.path==='/admin/editor'}"><slot /></div></main>
    <div v-if="inbox" class="veil inbox" @click.self="inbox=false"><section class="card" role="dialog" aria-label="消息中心">
      <div class="page-head"><h2>消息中心</h2><button class="btn" @click="inbox=false">关闭</button></div>
      <p v-if="!messages.length">暂无新评论或待审友链</p>
      <NuxtLink v-for="m in messages" :key="m.id" :to="m.to" class="entry" @click="inbox=false">{{m.label}}<b v-if="!seen.includes(m.id)">新</b></NuxtLink>
      <button v-if="unread" class="btn" @click="markRead">全部已读</button>
    </section></div>
  </div>
</template>
<script setup lang="ts">
const route=useRoute()
const {user,logout}=useAuth()
const name=computed(()=>user.value?.displayName || user.value?.username || '管理员')
const drawer=ref(false), inbox=ref(false), pending=ref(0)
const messages=ref<{id:string,label:string,to:string}[]>([]), seen=ref<string[]>([])
const unread=computed(()=>messages.value.filter(m=>!seen.value.includes(m.id)).length)
const key=()=>`nebula-read-${user.value?.id}`
function markRead(){seen.value=messages.value.map(m=>m.id);localStorage.setItem(key(),JSON.stringify(seen.value))}
async function refresh(){
  if(user.value?.role!=='ADMIN')return
  try {
    const [links,comments]=await Promise.all([adminFriendLinksApi.list(),adminCommentsApi.list(0,5)])
    const todo=links.filter(l=>l.status==='PENDING')
    pending.value=todo.length
    messages.value=[...todo.map(l=>({id:`link${l.id}`,label:`待审友链 · ${l.name}`,to:'/admin/links'})),...comments.content.map(c=>({id:`comment${c.id}`,label:`${c.authorName} · ${c.content.slice(0,32)}`,to:'/admin/comments'}))]
    seen.value=JSON.parse(localStorage.getItem(key()) || '[]')
  }catch{messages.value=[]}
}
onMounted(refresh)
watch(()=>route.fullPath,()=>{drawer.value=false;inbox.value=false;refresh()})
watch(inbox,v=>{if(v)refresh()})
function group(title:string, entries:string[][]){return {title,items:entries.map(([icon,label,path])=>({icon,label,path:path?'/admin'+(path==='/'?'':'/'+path):''}))}}
const sections=[group('概览',[['📊','数据看板','/'],['🔔','消息中心']]),group('内容管理',[['📝','文章管理','articles'],['✍️','写文章','editor'],['🖼️','媒体库','media'],['💬','评论管理','comments'],['🏷️','分类与标签','categories'],['🤝','友链管理','links'],['🗑️','回收站','trash']]),group('用户与权限',[['👥','读者管理','users'],['🔐','角色与权限','roles']]),group('系统',[['📈','服务监控','monitor'],['⚙️','系统设置','settings'],['📋','操作审计','audit']])]
const groups=computed(()=>sections.map(g=>({...g,items:g.items.filter(i=>canVisit(user.value?.role,i.path))})).filter(g=>g.items.length))
</script>
<style scoped>
.admin-shell{--color-bg:white;--color-surface:white;--color-surface-2:#f6f5f4;--color-text:#312f2d;--color-muted:#736f69;--color-border:#dedbd6;--color-border-light:#ebe9e5;--color-accent:#0075de;--color-blue:#0075de;--color-on-accent:white;--color-error:#be403e;--color-ok:#14803c;--color-warn:#b65000;--shadow-card:0 1px 2px #30241008,0 3px 9px #30241006;min-height:100vh;background:#f3f1ee;color:var(--color-text);font-size:14px;color-scheme:light}
aside{position:fixed;inset:0 auto 0 0;width:232px;display:flex;flex-direction:column;background:#f6f5f4;border-right:1px solid #e5e2de;z-index:51}
nav{overflow:auto;flex:1;padding:0 12px 12px}.brand,.identity,.footlinks{display:flex;align-items:center;gap:10px;color:inherit}.brand{font-weight:700;font-size:16px;padding:20px}.brand img{border-radius:10px}small{display:block;color:var(--color-muted);font-size:12px;font-weight:400}nav h2{margin:12px 10px 5px;font-size:11.5px;color:var(--color-muted);font-weight:500}button{cursor:pointer}button.entry,.footlinks button{border:0;font:inherit;background:transparent;color:inherit}.entry{display:flex;align-items:center;gap:11px;padding:8px 11px;min-height:36px;border-radius:7px;color:inherit;width:100%;text-align:left;overflow-wrap:anywhere}.entry:hover{background:#eae8e5;text-decoration:none}.entry.router-link-exact-active{background:#e3edf8;color:#0769bd;font-weight:600}.entry b{margin-left:auto;font-size:11px;background:#c94d46;color:white;padding:0 6px;border-radius:12px}footer{padding:14px 20px;border-top:1px solid var(--color-border)}.footlinks{margin-top:10px;justify-content:space-between;font-size:13px}
main{margin-left:232px;padding:36px 48px 60px}.workspace{max-width:1120px;margin:auto}.wide{max-width:1320px}.hamb{display:none}.veil{position:fixed;inset:0;z-index:50;background:#19161255;border:0}.inbox{display:grid;place-items:center;z-index:55}.inbox section{width:min(450px,94vw);max-height:85vh;overflow:auto;padding:22px}.inbox h2{font-size:19px}
:deep(.page-head),:deep(.table-filters),:deep(.row-actions){display:flex;align-items:center;gap:9px;flex-wrap:wrap}:deep(.page-head){justify-content:space-between;margin-bottom:22px}:deep(.admin-title){font-size:23px;letter-spacing:-.5px;margin:0}:deep(.admin-sub){margin:4px 0 0;font-size:13px;color:var(--color-muted)}:deep(.table-wrap),:deep(.empty),:deep(.card){background:white;border:1px solid var(--color-border-light);border-radius:14px;box-shadow:var(--shadow-card)}:deep(.table-wrap){overflow:auto}:deep(.data-table th){white-space:nowrap}:deep(.btn){white-space:nowrap}:deep(input),:deep(select),:deep(textarea){color:inherit}:deep(.table-filters){margin-bottom:14px}:deep(.stat-card){min-width:0}:deep(.btn-primary){background:#0075de;color:white}
 :deep(.form-select){border-radius:7px;border:1px solid var(--color-border);background:#fff;font:inherit;padding:7px 10px;min-height:35px}:deep(.form-input){background:white}:deep(.table-filters .form-input){height:35px}:deep(.admin-sub){line-height:1.5}:deep(.row-actions){gap:5px}:deep(.data-table .btn-sm){padding:5px 8px}:deep(.page-head-actions){display:flex;gap:8px;flex-wrap:wrap}:deep(.btn-primary:hover){background:#0066bf}
@media(max-width:1100px){main{padding:26px 22px}}
@media(max-width:768px){aside{transform:translateX(-100%)}aside.shown{transform:none}.hamb{display:block;margin-left:14px}.admin-shell{padding-top:12px}main{margin:0;padding:18px 14px}:deep(.stats-grid){grid-template-columns:repeat(2,minmax(0,1fr))}:deep(.stat-card){padding:12px}:deep(.stat-card-value){font-size:22px}}
</style>
