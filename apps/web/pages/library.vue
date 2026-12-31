<template><div class="page library">
  <h1>我的阅读</h1>
  <div class="tabs"><button v-for="entry in tabs" :key="entry.id" class="tab" :aria-pressed="kind===entry.id" :disabled="busy" @click="kind=entry.id;load()">{{entry.label}}</button></div>
  <div v-if="kind==='history'" class="privacy"><span>开启后，登录阅读的最近 100 篇文章会在设备间同步。关闭会清空历史。</span><button class="btn btn-sm" :disabled="busy" @click="toggleHistory">{{enabled?'关闭并清空':'开启阅读历史'}}</button></div>
  <p v-if="error" class="notice error">{{error}} <button class="btn" @click="load()">重试</button></p>
  <div v-else-if="!rows.length" class="empty">{{busy?'加载中…':'这里还没有文章'}}</div>
  <article v-for="row in rows" :key="row.slug"><div><NuxtLink :to="'/article/'+row.slug">{{row.title}}</NuxtLink><small>{{new Date(row.touched_at).toLocaleString('zh-CN')}}</small></div><button class="btn btn-sm" :disabled="busy" @click="remove(row.slug)">{{kind==='like'?'取消点赞':kind==='favorite'?'取消收藏':'移除记录'}}</button></article>
  <button v-if="more" class="btn" :disabled="busy" @click="load(page+1)">加载更多</button>
</div></template>
<script setup lang="ts">
definePageMeta({middleware:'auth'})
useHead({title:'我的阅读'})
const tabs=[{id:'favorite',label:'收藏'},{id:'like',label:'点赞'},{id:'history',label:'阅读历史'}]
type Entry={slug:string,title:string,touched_at:string}
const rows=ref<Entry[]>([]),kind=ref('favorite'),page=ref(0),enabled=ref(false),more=ref(false),busy=ref(true),error=ref('')
async function load(next=0){
  busy.value=true;error.value=''
  if(!next){rows.value=[];more.value=false}
  try{
    if(kind.value==='history')enabled.value=await request<boolean>('/api/me/history-enabled')
    const items=await request<Entry[]>(`/api/me/activity/${kind.value}?page=${next}`)
    rows.value.push(...items.slice(0,20));more.value=items.length>20;page.value=next
  }catch{error.value='列表加载失败'}finally{busy.value=false}
}
async function toggleHistory(){
  if(enabled.value && !confirm('关闭后将清空此账号的全部阅读历史，确定继续吗？'))return
  busy.value=true
  try{enabled.value=await request<boolean>(`/api/me/history-enabled?enabled=${!enabled.value}`,{method:'PUT'});await load()}
  catch{error.value='设置保存失败'}finally{busy.value=false}
}
async function remove(slug:string){
  busy.value=true
  try{await request(`/api/me/activity/${kind.value}/${encodeURIComponent(slug)}?active=false`,{method:'PUT'});await load()}
  catch{error.value='移除失败'}finally{busy.value=false}
}
onMounted(()=>load())
</script>
<style scoped>.library{max-width:780px;margin:auto}.tabs{margin:16px 0}.tab[aria-pressed=true]{color:var(--color-accent);background:var(--color-bg);font-weight:600}article,.privacy{display:flex;gap:12px;align-items:center;justify-content:space-between;padding:18px 0;border-bottom:1px solid var(--color-border)}article a{overflow-wrap:anywhere}small{display:block;color:var(--color-muted);margin-top:5px}button{white-space:nowrap}.privacy{font-size:13px;flex-wrap:wrap}</style>
