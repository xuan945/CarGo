<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
const props=defineProps({code:{type:String,default:'404'}});const route=useRoute();const message=computed(()=>props.code==='403'?'当前账号无权访问这个页面。你可以返回上一页，或联系管理员调整角色权限。':'这个页面不存在、已被移动，或链接已经失效。')
</script>
<template><main class="error-page"><div><b>{{code}}</b><h1>{{code==='403'?'无权访问':'页面不存在'}}</h1><p>{{message}}</p><p v-if="route.query.requestId" class="request">请求 ID：<code>{{route.query.requestId}}</code></p><RouterLink to="/"><el-button type="primary">返回首页</el-button></RouterLink><el-button v-if="code==='403'" @click="$router.back()">返回上一页</el-button></div></main></template>
<style scoped>.error-page{min-height:100vh;display:grid;place-items:center;text-align:center}.error-page>div{max-width:500px}.error-page b{font-size:90px;letter-spacing:-.07em;color:var(--el-color-primary)}.error-page h1{margin:0;font-size:28px}.error-page p{color:var(--el-text-color-secondary)}.request{font-size:12px}.request code{padding:4px 7px;background:var(--el-fill-color-light);border-radius:5px}.el-button{margin:15px 4px}</style>
