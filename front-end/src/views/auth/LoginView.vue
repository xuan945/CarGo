<script setup>
import { nextTick, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { notifyError } from '@/api/http'
const route = useRoute(); const router = useRouter(); const auth = useAuthStore()
const loading = ref(false); const form = reactive({ account: 'admin', password: 'admin123' })
const rules = { password: [{ required: true, message: '请输入密码' }, { min: 8, message: '密码至少 8 位' }], account: [{ required: true, message: '请输入账号' }], username: [{ required: true, message: '请输入用户名' }] }
async function submit() {
  loading.value = true
  try {
    await auth.login({ account: form.account, password: form.password })
    // 先让 Element Plus 移除登录页的全屏遮罩，再卸载登录组件。
    // 否则遮罩可能残留在 body 上，直到刷新页面才消失。
    loading.value = false
    await nextTick()
    await router.replace(auth.hasTenantContext ? (route.query.redirect || '/dealer/organizations') : '/tenant-unassigned')
  } catch (e) {
    notifyError(e)
  } finally {
    loading.value = false
  }
}
</script>
<template>
  <div v-loading.fullscreen.lock="loading" element-loading-text="正在登录并初始化…" class="auth-page">
    <RouterLink class="brand" to="/"><span>Car</span>Go</RouterLink>
    <section class="auth-card">
      <div><p class="kicker">经销协作平台</p><h1>欢迎回来</h1><p class="muted">账号由平台超级管理员在“租户与用户”中创建和授权。</p></div>
      <el-alert v-if="$route.query.redirect" type="warning" :closable="false" title="请先登录后继续访问" show-icon />
      <el-form :model="form" :rules="rules" label-position="top" @submit.prevent="submit">
        <el-form-item label="账号" prop="account"><el-input v-model="form.account" size="large" autocomplete="username" /></el-form-item>
        <el-form-item label="密码" prop="password"><el-input v-model="form.password" size="large" type="password" show-password autocomplete="current-password" @keyup.enter="submit" /></el-form-item>
        <el-button type="primary" size="large" native-type="submit" :loading="loading">登录</el-button>
      </el-form>
    </section>
  </div>
</template>
<style scoped>
.auth-page { min-height: 100vh; display:grid; place-items:center; padding:30px; background: radial-gradient(circle at 15% 10%, color-mix(in srgb, var(--el-color-primary) 9%, transparent), transparent 30%), var(--cargo-bg); }.brand { position:absolute; top:28px; left:34px; font-size:22px; font-weight:800; letter-spacing:-.05em; }.brand span,.kicker { color:var(--el-color-primary); }.auth-card { width:min(430px,100%); display:grid; gap:22px; padding:34px; background:var(--cargo-surface); border:1px solid var(--el-border-color-lighter); border-radius:16px; box-shadow:0 22px 60px rgba(24,35,55,.08); }.kicker { margin:0 0 7px; font-size:12px; font-weight:700; letter-spacing:.1em; }.auth-card h1 { margin:0 0 8px; font-size:27px; }.el-button { width:100%; }.switch { border:0; background:none; color:var(--el-color-primary); cursor:pointer; }.demo { margin:0; text-align:center; font-size:12px; color:var(--el-text-color-secondary); }.demo code { background:var(--el-fill-color-light); padding:2px 5px; border-radius:4px; }
</style>
