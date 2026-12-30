<template>
  <section class="card" id="cache">
    <header><h2>缓存与限流</h2><button class="btn btn-sm" :disabled="loading" @click="refresh">刷新</button></header>
    <p role="status" v-if="error">{{error}}</p>
    <template v-else-if="stats">
      <p :class="stats.connected?'ok':'muted'">{{stats.connected?'Redis 已连接':'Redis 不可用，已切换为数据库直读和单机限流'}}</p>
      <dl><div v-for="item in metrics" :key="item.label"><dt>{{item.label}}</dt><dd>{{item.value}}</dd></div></dl>
      <small>统计自本次后端启动以来的公开列表请求。缓存范围为分类、标签、公开友链。</small>
    </template>
  </section>
</template>
<script setup lang="ts">
const stats=ref<{connected:boolean,hits:number,misses:number,limited:number,errors:number}>()
const loading=ref(false),error=ref('')
const metrics=computed(()=>{
  const s=stats.value
  if(!s)return []
  const n=s.hits+s.misses
  return [{label:'命中率',value:n?`${(100*s.hits/n).toFixed(1)}%`:'—'}, {label:'命中次数',value:s.hits},
    {label:'回源次数',value:s.misses},{label:'限流次数',value:s.limited},{label:'连接或命令错误',value:s.errors}]
})
async function refresh(){
  loading.value=true;error.value=''
  try{stats.value=await request('/api/admin/cache')}
  catch{error.value='暂时无法获取缓存状态'}finally{loading.value=false}
}
onMounted(refresh)
</script>
<style scoped>
section{margin-top:18px;padding:22px}header{display:flex;justify-content:space-between;align-items:center}h2{font-size:17px;margin:0}dl{display:flex;gap:20px;flex-wrap:wrap}dt,small{color:var(--color-muted);font-size:12px}dd{font-size:20px;margin:0;font-weight:600}
</style>
