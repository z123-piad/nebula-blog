<template>
  <section class="page inbox-page">
    <header><div><h1>消息中心</h1><p class="muted">{{ unread }} 条未读 · 评论、审核结果与站点通知</p></div>
      <button class="btn" :disabled="busy || !unread" @click="mark(0)">全部已读</button>
    </header>
    <button v-if="pending" class="btn" @click="pending=false;load()">消息有更新，点击刷新</button>
    <div v-if="error" class="notice error">{{error}} <button class="btn" @click="load()">重试</button></div>
    <div v-else-if="!items.length" class="empty">{{busy?'正在加载…':'还没有消息'}}</div>
    <article v-for="item in items" :key="item.id" class="card" :class="{fresh:!item.read_at}">
      <header><strong>{{labels[item.kind]}}</strong><time>{{ new Date(item.created_at).toLocaleString('zh-CN') }}</time></header>
      <p>{{item.body}}</p>
      <footer><NuxtLink v-if="item.slug" :to="'/article/'+item.slug" @click="mark(item.id)">{{item.title}} ↗</NuxtLink>
      <button v-if="!item.read_at" class="btn btn-sm" :disabled="busy" @click="mark(item.id)">标为已读</button></footer>
    </article>
    <button v-if="more" class="btn" :disabled="busy" @click="load(items.at(-1)?.id)">加载更早消息</button>
  </section>
</template>
<script setup lang="ts">
definePageMeta({middleware:'auth'})
useHead({title:'消息中心'})
const labels={review:'审核结果',comment:'评论互动',site:'站点通知'}
type Note={id:number,kind:keyof typeof labels,created_at:string,read_at:string|null,slug:string|null,title:string|null,body:string}
const unread=useState('inbox-unread',()=>0)
const items=ref<Note[]>([]),more=ref(false),busy=ref(true),error=ref('')
async function load(before=0){
  busy.value=true;error.value=''
  try{
    const result=await request<{items:Note[],unread:number}>(`/api/me/inbox?before=${before}`)
    unread.value=result.unread;more.value=result.items.length>20
    items.value=[...(before?items.value:[]),...result.items.slice(0,20)]
  }catch{error.value='消息加载失败'}finally{busy.value=false}
}
async function mark(id:number){
  if(busy.value)return
  busy.value=true;error.value=''
  try{
    const count=await request<number>(`/api/me/inbox/read?id=${id}`,{method:'PUT'})
    for(const item of items.value)if(!id || item.id===id)item.read_at ||= new Date().toISOString()
    unread.value=Math.max(0,unread.value-count)
  }catch{error.value='更新已读状态失败'}finally{busy.value=false}
}
const pending=ref(false)
watch(useState('inbox-changes',()=>0),()=>{
  if(busy.value || items.value.length>20)pending.value=true
  else load()
})
onMounted(()=>load())
</script>
<style scoped>
.inbox-page{max-width:780px;margin:auto}header,footer{display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap}article{padding:20px;margin:14px 0;overflow-wrap:anywhere}article p{white-space:pre-wrap;margin:12px 0}.fresh{border-left:4px solid var(--color-accent)}time{color:var(--color-muted);font-size:12px}footer button{margin-left:auto}
</style>
