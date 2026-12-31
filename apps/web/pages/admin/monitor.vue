<template><div>
  <header class="page-head"><div><h1 class="admin-title">服务监控</h1><p class="admin-sub">每 15 秒刷新 · {{stamp || '正在读取'}} · API 统计自后端启动时起</p></div><button class="btn" :disabled="loading" @click="load">立即刷新</button></header>
  <div v-if="error" class="notice error">{{error}}</div>
  <template v-if="stats">
    <div class="stats-grid"><section v-for="card in cards" :key="card[0]" class="stat-card"><div class="stat-card-title">{{card[0]}}</div><div class="stat-card-value">{{card[1]}}</div></section></div>
    <section class="card"><h2>JVM 堆内存</h2><progress :value="stats.heapUsed" :max="stats.heapMax" />{{mib(stats.heapUsed)}} / {{mib(stats.heapMax)}} MiB
      <h2>数据库连接池</h2><template v-if="stats.poolMax"><progress :value="stats.active??0" :max="stats.poolMax" />正在使用 {{stats.active}} / {{stats.poolMax}} 个连接</template><span v-else>暂无连接池数据</span>
      <h2>运行状态</h2>运行 {{Math.floor(stats.uptime/3600)}} 小时 {{Math.floor(stats.uptime/60)%60}} 分钟 · JVM 活跃线程 {{stats.threads??'—'}}
    </section>
    <CachePanel />
  </template>
</div></template>
<script setup lang="ts">
definePageMeta({layout:'admin',middleware:'admin'})
useHead({title:'服务监控'})
type Report={requests:number,errors:number,meanMs:number|null,cpu:number|null,uptime:number,heapUsed:number,heapMax:number,active:number|null,poolMax:number|null,threads:number|null}
const stats=ref<Report>(),stamp=ref(''),loading=ref(false),error=ref('')
const mib=(bytes:number)=>Math.round(bytes/1048576)
const cards=computed(()=>{
  const s=stats.value
  return s?[['API 请求',s.requests],['服务端错误',s.errors],['平均耗时',s.meanMs==null?'—':`${s.meanMs.toFixed(1)} ms`],['进程 CPU',s.cpu==null?'—':`${(s.cpu*100).toFixed(1)}%`]]:[]
})
async function load(){
  if(loading.value||document.hidden)return
  loading.value=true
  try{stats.value=await request<Report>('/api/admin/monitor');stamp.value=new Date().toLocaleTimeString('zh-CN');error.value=''}
  catch{error.value='读取失败，显示上次成功的数据'}finally{loading.value=false}
}
let timer:ReturnType<typeof setInterval>
onMounted(()=>{load();timer=setInterval(load,15000)})
onBeforeUnmount(()=>clearInterval(timer))
</script>
<style scoped>.card{padding:22px}h2{font-size:16px;margin:20px 0 8px}h2:first-child{margin-top:0}progress{display:block;width:100%;accent-color:#0075de;margin-bottom:5px}</style>
