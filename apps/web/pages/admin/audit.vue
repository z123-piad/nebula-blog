<template><div>
  <header class="page-head"><div><h1 class="admin-title">操作审计</h1><p class="admin-sub">记录后台管理、文章与评论的写入请求，最新记录在前。</p></div><button class="btn" :disabled="busy" @click="load(0)">刷新</button></header>
  <form class="table-filters" @submit.prevent="load(0)"><input v-model="actor" type="number" min="1" placeholder="操作人 ID" class="form-input" style="max-width:180px"><button class="btn" :disabled="busy">查询</button></form>
  <p v-if="error" class="notice error">{{error}}</p><div v-else-if="!rows.length" class="empty">{{busy?'加载中…':'暂无操作记录'}}</div>
  <div v-else class="table-wrap"><table class="data-table"><thead><tr><th>操作时间</th><th>操作人</th><th>操作</th><th>目标</th><th>结果</th></tr></thead>
  <tbody><tr v-for="row in rows" :key="row.id"><td>{{new Date(row.created_at).toLocaleString('zh-CN')}}</td><td>#{{row.actor_id}} · {{roleNames[row.actor_role]}}</td><td>{{row.action}}</td><td style="overflow-wrap:anywhere">{{row.target}}</td><td>{{row.outcome}} · {{row.outcome<400?'成功':'失败'}}</td></tr></tbody></table></div>
  <button v-if="more" class="btn" :disabled="busy" @click="load(rows.at(-1)?.id || 0)">加载更早记录</button>
</div></template>
<script setup lang="ts">
definePageMeta({middleware:'admin',layout:'admin'})
useHead({title:'操作审计'})
type Audit={id:number,actor_id:number,actor_role:keyof typeof roleNames,created_at:string,action:string,target:string,outcome:number}
const rows=ref<Audit[]>([]),actor=ref(''),more=ref(false),busy=ref(false),error=ref('')
let filter=0
async function load(before:number){
  if(!before)filter=Number(actor.value)||0
  busy.value=true;error.value=''
  try{const data=await request<Audit[]>(`/api/admin/audit?before=${before}&actor=${filter}`);rows.value=[...(before?rows.value:[]),...data.slice(0,50)];more.value=data.length>50}
  catch{error.value='无法读取审计记录'}finally{busy.value=false}
}
onMounted(()=>load(0))
</script>
