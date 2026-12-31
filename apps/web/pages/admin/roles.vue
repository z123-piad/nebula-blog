<template><div><header class="page-head"><div><h1 class="admin-title">角色与权限</h1><p class="admin-sub">当前系统支持四种角色，成员角色在读者管理中调整。</p></div><NuxtLink class="btn btn-primary" to="/admin/users">管理成员</NuxtLink></header>
<p v-if="error" class="notice error">{{error}}</p><div class="split"><section class="card" v-for="role in roles" :key="role.id"><h2>{{role.name}} · {{members(role.id).length}} 人</h2><span v-for="m in members(role.id)" :key="m.id" class="tag">{{m.displayName || m.username}}{{user?.id===m.id?'（我）':''}}{{m.enabled?'':' · 已禁用'}}</span></section></div>
<div class="table-wrap"><table class="data-table"><thead><tr><th>权限范围</th><th v-for="role in roles" :key="role.id">{{role.name}}</th></tr></thead><tbody><tr v-for="r in matrix" :key="r[0]"><td v-for="(cell,i) in r" :key="i">{{cell}}</td></tr></tbody></table></div></div></template>
<script setup lang="ts">
import type { AuthUser } from '~/types/auth'
definePageMeta({middleware:'admin',layout:'admin'})
useHead({title:'角色与权限'})
const {user}=useAuth(),users=ref<AuthUser[]>([]),error=ref('')
const roles=Object.entries(roleNames).map(([id,name])=>({id,name}))
const members=(id:string)=>users.value.filter(u=>u.role===id)
const matrix=[['创建和发布文章','✓','✓','✓','✓'],['编辑文章','全部','全部','自己的','自己的'],['移入回收站','全部','自己的','自己的','自己的'],['评论审核','✓','—','✓','—'],['上传图片','✓','✓','—','—'],['分类与友链','✓','—','—','—'],['恢复或永久删除','✓','—','—','—'],['访问统计','✓','—','—','—'],['站点设置和审计','✓','—','—','—'],['用户与角色管理','✓','—','—','—']]
onMounted(async()=>{try{let page=0;do{const res=await adminApi.users(page++,50);users.value.push(...res.content);if(res.last)break}while(true)}catch{error.value='成员列表加载失败'}})
</script>
<style scoped>.split{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:16px;margin-bottom:20px}.card{padding:22px}h2{font-size:17px;margin:0 0 14px}.tag{margin:4px}</style>
