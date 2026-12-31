<template>
  <div>
    <header class="page-head"><div><h1 class="admin-title">数据看板</h1><p class="admin-sub">{{today}} · 站点概览</p></div>
      <div class="tools"><select v-model.number="range" class="form-select" aria-label="统计周期"><option v-for="n in [7,14,30]" :key="n" :value="n">近 {{n}} 天</option></select><button class="btn" :disabled="loading" @click="load">刷新</button><button class="btn" :disabled="!data" @click="download">↓ 导出报告</button><NuxtLink class="btn btn-primary" to="/admin/editor">＋ 写文章</NuxtLink></div>
    </header>
    <p v-if="error" class="notice error">{{error}}</p><p v-else-if="!data" class="state">正在读取站点数据…</p>
    <template v-if="data">
      <div class="stats-grid"><div v-for="card in cards" :key="card.title" class="stat-card"><div class="stat-card-title">{{card.title}}<span :class="'stat-icon tag-'+card.color">{{card.icon}}</span></div><div class="stat-card-value">{{card.value.toLocaleString()}}</div><small>{{card.hint}}</small></div></div>
      <div class="charts"><section class="box trend"><h2>访问趋势 <small>近 {{range}} 天 · {{sum}} 次</small></h2>
        <div class="bars"><div v-for="day in days" :key="day.date" class="column" :title="`${day.date} · ${day.count} 次`"><span v-if="day.count && range<=14">{{day.count}}</span><i :style="{height:day.count/max*82+'%'}" /></div></div>
        <div class="axis"><span v-for="day in days.filter((_,i)=> i%Math.ceil(range/5)===0 || i===range-1)" :key="day.date">{{day.date.slice(5)}}</span></div>
        <p>按北京时间统计前台页面加载次数，不含后台访问及站内无刷新跳转。启用统计前无历史记录。</p>
      </section>
      <div class="right"><section class="box"><h2>流量来源</h2><div v-for="item in sources" :key="item.name" class="source"><span>{{item.name}}</span><div><i :style="{width:item.ratio+'%',background:item.color}" /></div><strong>{{item.ratio}}%</strong></div></section>
        <section class="box"><h2>读者与互动</h2><div class="metrics"><div v-for="m in [['注册用户',data.userCount],['7 天活跃',data.activeUsers],['文章阅读',data.viewCount]]" :key="m[0]"><strong>{{m[1]}}</strong><small>{{m[0]}}</small></div></div></section></div>
      </div>
      <div class="bottom"><section class="box"><h2>热门文章 <small>TOP 5</small></h2><NuxtLink v-for="(a,i) in data.topArticles.slice(0,5)" :key="a.slug" class="row" :to="'/article/'+a.slug"><b>{{i+1}}</b><span>{{a.title}}</span><small>{{a.viewCount}}</small></NuxtLink><p v-if="!data.topArticles.length">暂无公开文章</p></section>
        <section class="box"><h2>最新评论 <NuxtLink to="/admin/comments">全部 →</NuxtLink></h2><div v-for="c in data.recentComments.slice(0,4)" :key="c.id" class="comment"><strong>{{c.authorName}}</strong><p>{{c.content}}</p></div><p v-if="!data.recentComments.length" class="none">还没有评论，读者留言后会显示在这里。</p></section>
        <section class="box"><h2>快捷操作</h2><div class="quick"><NuxtLink v-for="r in shortcuts" :key="r[0]" :to="'/admin/'+r[0]">{{r[1]}}</NuxtLink></div><h3>待办事项</h3><NuxtLink class="todo" to="/admin/links">待审核友链 <b>{{pending}}</b></NuxtLink><NuxtLink class="todo" to="/admin/articles?status=DRAFT">待发布草稿 <b>{{data.draftCount}}</b></NuxtLink></section>
      </div>
    </template>
  </div>
</template>
<script setup lang="ts">
import type { Dashboard } from '~/types/admin'
definePageMeta({middleware:'admin',layout:'admin'})
useHead({title:'数据看板'})
const data=ref<Dashboard>(),loading=ref(false),error=ref(''),range=ref(14),pending=ref(0)
const traffic=ref<{total:number,days:Record<string,Record<string,number>>}>({total:0,days:{}})
const now=useState('admin-time',()=>Date.now())
const date=(offset:number)=>new Date(now.value+28800000-offset*86400000).toISOString().slice(0,10)
const today=computed(()=>date(0))
const days=computed(()=>Array.from({length:range.value},(_,i)=>{
  const key=date(range.value-1-i), values=traffic.value.days[key]||{}
  return {date:key,values,count:Object.values(values).reduce((a,b)=>a+b,0)}
}))
const sum=computed(()=>days.value.reduce((s,d)=>s+d.count,0))
const max=computed(()=>Math.max(1,...days.value.map(d=>d.count)))
const sources=computed(()=>['直接访问','搜索','社交','站内','其他外链'].map((name,i)=>({name,color:['#237ee2','#27a494','#8460ce','#e79243','#9a9690'][i],ratio:Math.round(100*days.value.reduce((s,d)=>s+(d.values[name]||0),0)/(sum.value||1))})))
const cards=computed(()=>[
  {title:'总访问量',value:traffic.value.total,icon:'◉',color:'blue',hint:'自启用统计起'},
  {title:'今日访问',value:days.value.at(-1)?.count??0,icon:'⚡',color:'teal',hint:`昨日 ${days.value.at(-2)?.count??0} 次`},
  {title:'文章总数',value:data.value?.articleCount??0,icon:'✎',color:'purple',hint:`已发布 ${data.value?.publishedCount} · 草稿 ${data.value?.draftCount}`},
  {title:'累计评论',value:data.value?.commentCount??0,icon:'☵',color:'orange',hint:'含评论和回复'}])
const shortcuts=[['editor','✎ 写文章'],['comments','评论管理'],['categories','分类与标签'],['settings','站点设置']]
async function load(){
  loading.value=true;error.value=''
  try {
    const [overview,stats,links]=await Promise.all([dashboardApi.overview(),request<typeof traffic.value>('/console-data/traffic'),adminFriendLinksApi.list()])
    now.value=Date.now();data.value=overview;traffic.value=stats;pending.value=links.filter(l=>l.status==='PENDING').length
  }catch(e){error.value=e instanceof Error?e.message:'读取失败'}finally{loading.value=false}
}
function download(){
  const names=sources.value.map(s=>s.name)
  const rows=[['日期','访问量',...names],...days.value.map(d=>[d.date,d.count,...names.map(n=>d.values[n]||0)])]
  const a=document.createElement('a');a.href=URL.createObjectURL(new Blob(['\ufeff'+rows.map(r=>r.join(',')).join('\r\n')],{type:'text/csv;charset=utf-8'}));a.download=`nebula-${today.value}-${range.value}d.csv`;a.click();setTimeout(()=>URL.revokeObjectURL(a.href),1000)
}
onMounted(load)
</script>
<style scoped>
.tools,.metrics,.axis,h2,.todo,.row,.source{display:flex;align-items:center;justify-content:space-between;gap:8px}.tools{flex-wrap:wrap}.stat-icon{margin-left:auto;border-radius:8px;padding:3px 8px}.stat-card-value{font-weight:680}.charts,.bottom,.right,.quick{display:grid;gap:16px}.charts{grid-template-columns:minmax(0,1.85fr) minmax(265px,1fr)}.bottom{grid-template-columns:1.15fr 1fr 1fr;margin-top:16px}.box{min-width:0;background:white;padding:20px;border:1px solid #e9e6e0;border-radius:14px;box-shadow:var(--shadow-card)}h2{font-size:16px;margin:0 0 16px}h3{font-size:13px;margin:18px 0 6px}small,p,.axis,h2 a{font-size:12px;color:#78746f;font-weight:400}p{margin:10px 0 0}.trend{display:flex;flex-direction:column}.bars{display:flex;align-items:stretch;gap:2%;flex:1;min-height:175px;margin:10px 0;background:repeating-linear-gradient(to top,#edece9 0 1px,transparent 1px 25%)}.column{flex:1;min-width:0;display:flex;flex-direction:column;justify-content:flex-end;align-items:center;background:#f6f6f875;font-size:11px}.column i{display:block;width:100%;min-height:2px;background:#2987e6;border-radius:5px 5px 0 0}.source{font-size:12px;margin-top:8px}.source span{width:55px}.source div{flex:1;background:#f4f3f1}.source i{display:block;height:7px;border-radius:6px}.source strong{width:38px;text-align:right}.metrics strong{display:block;font-size:20px}.row,.comment{padding:10px 0;border-top:1px solid #f1efec;color:inherit;font-size:13px}.row span{flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.row b,.todo b{color:#0075de}.quick{grid-template-columns:1fr 1fr;gap:8px}.quick a{background:#f6f5f4;padding:9px 0;border-radius:7px;text-align:center;color:inherit;font-size:13px}.todo{color:inherit;font-size:13px;padding:4px 0}.none{padding:30px 0;text-align:center}.comment p{overflow-wrap:anywhere}
@media(max-width:1100px){.bottom{grid-template-columns:1fr 1fr}.charts{grid-template-columns:1fr}.right{grid-template-columns:1fr 1fr}}@media(max-width:650px){.right,.bottom{grid-template-columns:1fr}.box{padding:15px}.tools{gap:5px}.tools .btn{padding:6px 9px}}
</style>
