<template><div><header class="page-head"><div><h1 class="admin-title">角色与权限</h1><p class="admin-sub">当前系统支持两种角色，成员角色在读者管理中调整。</p></div><NuxtLink class="btn btn-primary" to="/admin/users">管理成员</NuxtLink></header>
<p v-if="error" class="alert error">{{error}}</p><div class="split"><section class="card" v-for="role in roles" :key="role.id"><h2>{{role.name}} · {{members(role.id).length}} 人</h2><span v-for="m in members(role.id)" :key="m.id" class="tag">{{m.displayName || m.username}}{{user?.id===m.id?'（我）':''}}{{m.enabled?'':' · 已禁用'}}</span></section></div>
<div class="table-wrap"><table class="data-table"><thead><tr><th>权限范围</th><th>管理员</th><th>普通用户</th></tr></thead><tbody><tr v-for="r in matrix" :key="r[0]"><td>{{r[0]}}</td><td class="ok">✓</td><td>{{r[1]}}</td></tr></tbody></table></div></div></template>
<script setup lang="ts">
import type { AuthUser } from '~/types/auth'
definePageMeta({middleware:'admin',layout:'admin'})
useHead({title:'角色与权限'})
const {user}=useAuth(),users=ref<AuthUser[]>([]),error=ref('')
const roles=[{id:'ADMIN',name:'管理员'},{id:'USER',name:'普通用户'}]
const members=(id:string)=>users.value.filter(u=>u.role===id)
const matrix=[['创建和发布文章','✓'],['删除文章','仅自己的文章'],['发表评论','✓'],['管理评论','自己的评论及自己文章下的评论'],['媒体上传','—'],['分类与友链管理','—'],['回收站恢复和永久删除','—'],['查看访问统计','—'],['管理用户及角色','—'],['修改站点设置','—']]
onMounted(async()=>{try{let page=0;do{const res=await adminApi.users(page++,50);users.value.push(...res.content);if(res.last)break}while(true)}catch{error.value='成员列表加载失败'}})
</script>
<style scoped>.split{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:16px;margin-bottom:20px}.card{padding:22px}h2{font-size:17px;margin:0 0 14px}.tag{margin:4px}</style>
