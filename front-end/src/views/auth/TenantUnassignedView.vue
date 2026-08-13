<script setup>
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

function logout() {
  auth.logout()
  location.assign('/login')
}
</script>

<template>
  <main class="unassigned-page">
    <RouterLink class="brand" to="/"><span>Car</span>Go</RouterLink>
    <section class="state-card">
      <p class="kicker">账号已认证</p>
      <h1>尚未分配租户</h1>
      <p>
        {{ auth.user?.fullName || auth.user?.username }} 已成功登录，但当前账号还没有加入任何租户，
        暂时无法进入管理后台。请联系平台超级管理员完成租户分配后重新登录。
      </p>
      <el-button type="primary" @click="logout">退出登录</el-button>
    </section>
  </main>
</template>

<style scoped>
.unassigned-page { min-height: 100vh; display: grid; place-items: center; padding: 30px; background: var(--cargo-bg); }
.brand { position: absolute; top: 28px; left: 34px; font-size: 22px; font-weight: 800; letter-spacing: -.05em; }
.brand span,.kicker { color: var(--el-color-primary); }
.state-card { width: min(520px, 100%); padding: 38px; text-align: center; background: var(--cargo-surface); border: 1px solid var(--el-border-color-lighter); border-radius: 16px; box-shadow: 0 22px 60px rgba(24,35,55,.08); }
.kicker { margin: 0 0 8px; font-size: 12px; font-weight: 700; letter-spacing: .1em; }
h1 { margin: 0 0 14px; font-size: 28px; }
p:not(.kicker) { margin: 0 0 24px; color: var(--el-text-color-secondary); line-height: 1.8; }
</style>
