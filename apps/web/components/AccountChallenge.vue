<template>
  <div class="field">
    <label class="form-label" for="challenge-answer">验证码 · {{ challenge?.question || '请稍候' }}</label>
    <div class="challenge">
      <input id="challenge-answer" v-model="answer" class="form-input" inputmode="numeric" pattern="[0-9]{1,2}" maxlength="2" required autocomplete="off" placeholder="输入计算结果">
      <button class="btn btn-sm" type="button" :disabled="busy" @click="renew">换一道</button>
    </div>
    <small aria-live="polite">{{ error || '有效期 2 分钟，每题只能提交一次' }}</small>
  </div>
</template>
<script setup lang="ts">
const challenge=ref<{id:string,question:string}>()
const answer=ref(''), error=ref(''), busy=ref(false)
async function renew(){
  if(busy.value)return
  busy.value=true;answer.value='';challenge.value=undefined;error.value=''
  try{ challenge.value=await request('/api/auth/challenge') }
  catch(e){error.value=e instanceof Error?e.message:'无法获取验证码，请重试'}
  finally{busy.value=false}
}
function headers(): Record<string,string> {
  if(!challenge.value || !answer.value)throw new Error('请先完成验证码')
  return {'X-Challenge-Id':challenge.value.id,'X-Challenge-Answer':answer.value}
}
onMounted(renew)
defineExpose({headers,renew})
</script>
<style scoped>.challenge{display:flex;align-items:center;gap:10px}.challenge input{min-width:0}.challenge button{white-space:nowrap}small{color:var(--color-muted)}</style>
