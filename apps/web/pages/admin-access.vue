<template><section class="card" style="padding:32px;max-width:560px;margin:48px auto"><h1>此账号没有管理权限</h1><p>当前账号 {{user?.displayName || user?.username}} 的角色是普通用户。请切换到管理员账号，或请站点管理员在「读者管理」中调整角色。</p><button class="btn btn-primary" @click="switchUser">切换管理员账号</button> <NuxtLink to="/">返回前台</NuxtLink></section></template>
<script setup lang="ts">
const {user,clear}=useAuth()
async function switchUser(){clear();await navigateTo('/login?redirect=/admin')}
</script>
