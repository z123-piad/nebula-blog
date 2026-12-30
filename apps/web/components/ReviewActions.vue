<template><span class="review"><span class="tag" :class="item.review==='APPROVED'?'tag-green':'tag-orange'">{{labels[item.review]}}</span><button v-for="status in options" :key="status" class="btn btn-sm" :disabled="busy" @click="change(status)">{{status==='APPROVED'?'通过':'拒绝'}}</button><small v-if="error">{{error}}</small></span></template>
<script setup lang="ts">
const props=defineProps<{item:{id:number,review:'PENDING'|'REJECTED'|'APPROVED'}}>()
const emit=defineEmits(['changed'])
const labels={PENDING:'待审核',APPROVED:'已通过',REJECTED:'已拒绝'}
const options=computed(()=>['APPROVED','REJECTED'].filter(v=>v!==props.item.review))
const busy=ref(false),error=ref('')
async function change(status:string){
  busy.value=true
  try{await request(`/api/admin/comments/${props.item.id}/review?status=${status}`,{method:'PUT'});emit('changed')}
  catch{error.value='审核失败，请刷新后重试'}finally{busy.value=false}
}
</script>
<style scoped>.review{display:inline-flex;gap:5px;align-items:center;flex-wrap:wrap}</style>
