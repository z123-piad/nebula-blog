<template><div>
  <header class="page-head"><div><h1 class="admin-title">媒体库</h1><p class="admin-sub">{{files.length}} 张图片 · 已用 {{(used/1048576).toFixed(2)}} MB / 2 GB</p></div><button class="btn btn-primary" :disabled="busy" @click="picker?.click()">上传图片</button></header>
  <input ref="picker" type="file" hidden multiple accept="image/png,image/jpeg,image/webp" @change="pick">
  <button class="drop" :disabled="busy" @dragover.prevent @drop.prevent="upload($event.dataTransfer?.files)" @click="picker?.click()">{{busy?'正在上传…':'拖放图片到这里，或点击选择文件'}}<small>JPEG、PNG、WebP · 每张上限 5 MB · 上传后可公开访问</small></button>
  <div class="table-filters"><input class="form-input" placeholder="按文件名搜索" v-model="keyword"><select class="form-select" aria-label="图片格式" v-model="type"><option value="">所有格式</option><option v-for="t in ['jpg','png','webp']" :key="t">{{t}}</option></select><select class="form-select" aria-label="排序" v-model="sort"><option value="time">最近上传</option><option value="size">文件大小</option><option value="name">文件名称</option></select><button class="btn" @click="list=!list">{{list?'网格':'列表'}}</button><progress :value="used" :max="2*1024**3" /></div>
  <p v-if="notice" role="status">{{notice}}</p><p v-if="!shown.length" class="empty">{{files.length?'没有匹配的图片':'还没有图片'}}</p>
  <div class="gallery" :class="{list}"><article v-for="f in shown" :key="f.id" class="card"><a :href="'/site-media/'+f.id" target="_blank" rel="noopener"><img :src="'/site-media/'+f.id" :alt="f.name" loading="lazy"></a><div>{{f.name}}<small>{{Math.ceil(f.size/1024)}} KB · {{f.storage || '本地'}}</small></div><button class="btn btn-sm" @click="copy(f.id)">复制 Markdown</button></article></div>
</div></template>
<script setup lang="ts">
definePageMeta({middleware:'admin',layout:'admin'})
useHead({title:'媒体库'})
type FileRow={storage?:string,id:string,name:string,size:number,time:number}
const sort=ref('time')
const files=ref<FileRow[]>([]),picker=ref<HTMLInputElement>(),keyword=ref(''),type=ref(''),list=ref(false),notice=ref(''),busy=ref(false)
const {token}=useAuth()
const used=computed(()=>files.value.reduce((s,f)=>s+f.size,0))
const shown=computed(()=>files.value.filter(f=>f.name.toLowerCase().includes(keyword.value.toLowerCase()) && f.id.endsWith(type.value)).sort((a,b)=>sort.value==='size'?b.size-a.size:sort.value==='name'?a.name.localeCompare(b.name):b.time-a.time))
onMounted(async()=>{try{files.value=await request<FileRow[]>('/console-data/media')}catch{notice.value='读取图片失败'}})
function pick(){if(picker.value){upload(picker.value.files);picker.value.value=''}}
async function upload(input?:FileList|null){
 if(!input || busy.value)return
 const selected=Array.from(input);busy.value=true;notice.value=''
 try{for(const file of selected){
  if(file.size>5242880)throw new Error('文件过大')
  const body=new FormData();body.append('file',file)
  const row=await $fetch<FileRow>('/console-data/media',{method:'POST',headers:{authorization:`Bearer ${token.value}`},body})
  files.value.unshift(row)
 }}catch{notice.value='上传失败，请检查图片格式、文件大小及剩余空间。'}finally{busy.value=false}
}
async function copy(id:string){const text=`![图片](/site-media/${id})`;try{await navigator.clipboard.writeText(text);notice.value='已复制，可粘贴到文章正文'}catch{notice.value=text}}
</script>
<style scoped>
.drop{border:1px dashed #8db7e4;background:#f1f7ff;color:#1266bf;display:block;width:100%;border-radius:14px;padding:32px;cursor:pointer;margin-bottom:16px}small{display:block;margin:6px 0;color:#706f6a}.gallery{display:grid;grid-template-columns:repeat(auto-fill,minmax(170px,1fr));gap:14px}.gallery img{width:100%;height:120px;object-fit:cover;border-radius:8px}.card{overflow-wrap:anywhere;padding:12px}.list{grid-template-columns:1fr}.list article{display:flex;align-items:center;justify-content:space-between;gap:8px}.list img{width:70px;height:54px}.form-input{max-width:230px}
</style>
