<template><div><header class="page-head"><div><h1 class="admin-title">系统设置</h1><p class="admin-sub">保存后对所有访客生效</p></div></header><div class="settings"><nav><a href="#base">基本设置</a><a href="#seo">搜索与页脚</a><a href="#cache">缓存与限流</a></nav><div><form class="card" @submit.prevent="save"><h2 id="base">基本设置</h2><label>博客名称<input required maxlength="40" class="form-input" v-model="form.name"></label><label>首页副标题<input required maxlength="80" class="form-input" v-model="form.subtitle"></label><h2 id="seo">搜索与页脚</h2><label>SEO 简介<textarea required class="form-input" maxlength="240" v-model="form.description" /></label><label>页脚文案<input required class="form-input" maxlength="120" v-model="form.footer"></label><p role="status">{{notice}}</p><button class="btn btn-primary" :disabled="saving || !site">保存修改</button> <button class="btn" type="button" @click="reset">撤销修改</button></form><CachePanel /></div></div></div></template>
<script setup lang="ts">
definePageMeta({layout:'admin',middleware:'admin'})
useHead({title:'系统设置'})
const {data:site,refresh}=await useFetch('/console-data/site',{key:'site-config'})
const form=reactive({name:'',subtitle:'',description:'',footer:''}),notice=ref(''),saving=ref(false)
function reset(){Object.assign(form,site.value);notice.value=''}
reset()
async function save(){saving.value=true;try{await request('/console-data/site',{method:'PUT',body:JSON.stringify(form)});await refresh();reset();notice.value='已保存'}catch{notice.value='保存失败，请检查内容和账号权限'}finally{saving.value=false}}
</script>
<style scoped>.settings{display:grid;grid-template-columns:170px 1fr;gap:16px}nav a,label{display:block;margin:14px 0}.form-input{margin-top:6px;width:100%}form{padding:24px}h2{font-size:17px;margin:12px 0}@media(max-width:730px){.settings{display:block}nav{display:flex;gap:14px}}</style>
