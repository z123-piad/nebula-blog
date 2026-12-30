<template>
  <div class="layout" :data-theme="theme">
    <header class="header">
      <div class="container">
        <NuxtLink to="/" class="logo">🌌 {{site?.name || 'Nebula Blog'}}</NuxtLink>

        <button class="btn menu-toggle" aria-controls="site-nav" :aria-expanded="open" @click="open = !open">{{ open ? '收起' : '菜单 ☰' }}</button>
        <nav id="site-nav" class="nav" :class="{ expanded: open }" @keydown.esc="open = false">
          <NuxtLink to="/">首页</NuxtLink>
          <NuxtLink to="/archive">归档</NuxtLink>
          <NuxtLink to="/categories">分类</NuxtLink>
          <NuxtLink to="/links">友链</NuxtLink>
          <NuxtLink to="/about">关于</NuxtLink>

          <!-- 管理员才看到的入口 -->
          <NuxtLink v-if="user && user.role!=='USER'" :to="consoleHome(user.role)" class="btn nav-auth">🛠️ 管理后台</NuxtLink>

          <button
            class="theme-toggle"
            :title="theme === 'dark' ? '切换到亮色' : '切换到暗色'"
            @click="toggle"
          >
            {{ theme === 'dark' ? '☀️' : '🌙' }}
          </button>

          <!-- 未登录：登录 / 注册 -->
          <template v-if="!isLoggedIn">
            <NuxtLink to="/login" class="btn nav-auth">登录</NuxtLink>
            <NuxtLink to="/register" class="nav-write">注册</NuxtLink>
          </template>

          <!-- 已登录：显示用户名 + 退出 -->
          <template v-else>
            <NuxtLink to="/write" class="nav-write">✍️ 写文章</NuxtLink>
            <NuxtLink to="/inbox" title="消息中心">消息{{unread?` (${unread})`:''}}</NuxtLink>
            <NuxtLink to="/me" class="nav-user" :title="'个人中心'">
              {{ user?.displayName || user?.username }}
            </NuxtLink>
            <button class="btn btn-sm btn-ghost" @click="onLogout">退出</button>
          </template>
        </nav>
      </div>
    </header>

    <main class="main">
      <div class="container">
        <slot />
      </div>
    </main>

    <footer class="footer">
      <div class="container">
        <p>© {{ year }} {{site?.name || 'Nebula Blog'}} · {{site?.footer || '用最新技术栈从零搭建'}}</p>
        <p class="muted small">
          Spring Boot 3.5.3 + Java 25 · Nuxt 4 + Vue 3
        </p>
      </div>
    </footer>
  </div>
</template>

<script setup lang="ts">
const {data:site}=await useFetch('/console-data/site',{key:'site-config'})
useHead(()=>({titleTemplate:`%s | ${site.value?.name || 'Nebula Blog'}`,meta:[{name:'description',content:site.value?.description || '个人博客'}]}))
const open = ref(false)
const route = useRoute()
watch(() => route.fullPath, () => { open.value = false })
const year = new Date().getFullYear()
const { theme, toggle } = useTheme()
const { isLoggedIn, isAdmin, user, logout } = useAuth()

const {token}=useAuth()
const unread=useState('inbox-unread',()=>0)
const changes=useState('inbox-changes',()=>0)
const api=useRuntimeConfig().public.apiBase
let controller:AbortController|undefined
let retry:ReturnType<typeof setTimeout>|undefined
let last=''
function stopStream(){
  controller?.abort();controller=undefined;clearTimeout(retry)
}
async function connect(){
  stopStream()
  if(!token.value || !user.value || document.hidden)return
  const current=new AbortController()
  controller=current
  let stalled=false
  function timeout(){stalled=true;current.abort()}
  let watchdog=setTimeout(timeout,20000)
  try{
    const res=await fetch(`${api}/api/me/inbox/events`,{headers:{Authorization:`Bearer ${token.value}`,Accept:'text/event-stream'},signal:current.signal,cache:'no-store'})
    if(!res.ok || !res.body)throw new Error('inbox stream unavailable')
    const reader=res.body.pipeThrough(new TextDecoderStream()).getReader()
    let buffer=''
    while(!current.signal.aborted){
      const chunk=await reader.read()
      if(chunk.done)break
      buffer+=chunk.value
      const lines=buffer.split('\n');buffer=lines.pop()||''
      for(const line of lines){
        if(!line.startsWith('data:') || current.signal.aborted)continue
        clearTimeout(watchdog);watchdog=setTimeout(timeout,20000)
        const state=JSON.parse(line.slice(5))
        const stamp=`${state.newest}/${state.total}/${state.unread}`
        if(last && stamp!==last && route.path==='/inbox')changes.value++
        unread.value=state.unread;last=stamp
      }
    }
  }catch{
    if(current!==controller || (current.signal.aborted && !stalled))return
    try{const summary=await request<{unread:number}>('/api/me/inbox');if(current===controller && !document.hidden){unread.value=summary.unread;changes.value++}}catch{/* retry below */}
  }finally{
    clearTimeout(watchdog)
    if(current===controller && (!current.signal.aborted || stalled))retry=setTimeout(connect,8000)
  }
}
watch(()=>user.value?.id,()=>{if(import.meta.client){last='';unread.value=0;connect()}})
onMounted(()=>{connect();document.addEventListener('visibilitychange',connect)})
onBeforeUnmount(()=>{stopStream();document.removeEventListener('visibilitychange',connect)})
async function onLogout() {
  await logout()
}
</script>

<style scoped>
.menu-toggle { display: none; }
@media (max-width: 980px) {
  .header .container { flex-flow: row wrap; height: auto; padding-block: 10px; gap: 10px; }
  .menu-toggle { display: block; margin-left: auto; }
  .nav { display: none; }
  .nav.expanded { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); width: 100%; gap: 6px; max-height: 65vh; overflow-y: auto; }
  .nav a, .nav button { padding: 10px; min-height: 44px; text-align: center; overflow-wrap: anywhere; }
}
</style>
