<script setup>
import { useAuthStore } from '@/stores/auth'
import { useCustomerStore } from '@/stores/customer'
import ThemeToggle from '@/components/ThemeToggle.vue'
import AgentDock from '@/components/agent/AgentDock.vue'
import { useAgentStore } from '@/stores/agent'
const auth = useAuthStore()
const customer = useCustomerStore()
const agent = useAgentStore()
function logout() { auth.logout(); location.assign('/') }
function logoutCustomer() { agent.reset(); customer.logout() }
</script>
<template>
  <header class="portal-header">
    <div class="page-shell nav-inner">
      <RouterLink class="brand" to="/"><span>Car</span>Go</RouterLink>
      <nav><RouterLink to="/vehicles">新车</RouterLink><RouterLink to="/pre-owned-vehicles">二手车</RouterLink><RouterLink to="/auctions">拍卖</RouterLink><RouterLink to="/flash-sales">秒杀</RouterLink></nav>
      <div class="nav-actions"><ThemeToggle /><RouterLink v-if="!customer.isAuthenticated" to="/customer-login"><el-button>买家登录</el-button></RouterLink><el-button v-else text @click="logoutCustomer">{{ customer.customer?.username }} · 退出</el-button><RouterLink v-if="!auth.isAuthenticated" to="/login"><el-button>后台登录</el-button></RouterLink><template v-else><RouterLink to="/dealer"><el-button type="primary">管理后台</el-button></RouterLink><el-button text @click="logout">退出</el-button></template></div>
    </div>
  </header>
  <main class="portal-main"><RouterView /></main>
  <AgentDock v-if="customer.isAuthenticated" />
  <footer><div class="page-shell">CarGo 汽车展销与车商协作平台 <span>· 演示环境</span></div></footer>
</template>
<style scoped>
.portal-header { position: sticky; top: 0; z-index: 20; height: 64px; background: var(--cargo-nav); border-bottom: 1px solid var(--el-border-color-lighter); backdrop-filter: blur(12px); }
.nav-inner, .nav-actions, nav { display: flex; align-items: center; }
.nav-inner { height: 100%; gap: 38px; }.brand { font-size: 21px; font-weight: 800; letter-spacing: -.05em; }.brand span { color: var(--el-color-primary); }
nav { gap: 26px; font-size: 14px; }nav a { color: var(--el-text-color-regular); }nav a.router-link-active { color: var(--el-color-primary); font-weight: 600; }.nav-actions { margin-left: auto; gap: 8px; }
.portal-main { min-height: calc(100vh - 124px); }footer { padding: 20px 0; border-top: 1px solid var(--el-border-color-lighter); color: var(--el-text-color-secondary); font-size: 13px; }footer span { float: right; }
@media (max-width: 680px) { nav { display: none; }.nav-inner { gap: 10px; }.nav-actions .el-button { padding-inline: 10px; } }
</style>
