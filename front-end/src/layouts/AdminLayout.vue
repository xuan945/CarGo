<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { House, OfficeBuilding, Van, Refresh, Connection, Tickets, Key, Grid, OfficeBuilding as TenantIcon, Timer, MagicStick, Cpu } from '@element-plus/icons-vue'
import ThemeToggle from '@/components/ThemeToggle.vue'
import { useAuthStore } from '@/stores/auth'
import { useOrganizationStore } from '@/stores/organization'
import { notifyError } from '@/api/http'
import { permissionApi } from '@/api/resources'
const route = useRoute(); const router = useRouter(); const auth = useAuthStore(); const organization = useOrganizationStore()
const initializing = ref(true); const navigating = ref(false); const routeAccess = ref({})
const active = computed(() => route.path)
const displayName = computed(() => auth.user?.fullName || auth.user?.username || '—')
const currentRoles = ref([])
const roleNames = computed(() => {
  const names = [...new Set(currentRoles.value.map((item) => item.roleName))]
  if (auth.isPlatformAdmin && !names.includes('平台超级管理员')) names.unshift('平台超级管理员')
  if (auth.user?.tenantSuperAdmin && !names.includes('租户超级管理员')) names.push('租户超级管理员')
  return names
})
const organizationNames = computed(() => organization.contexts.map((item) => item.name))
const openGroups = computed(() => route.path.startsWith('/dealer/permissions') ? ['/dealer/permissions'] : (route.path.startsWith('/platform/business-modeler') ? ['/platform/business-modeler'] : []))
const menu = [
  { path: '/dealer/organizations', label: '组织与成员', icon: OfficeBuilding, permission: 'organization:read' },
  { path: '/dealer/vehicles', label: '新车管理', icon: Van, permission: 'vehicle:read' },
  { path: '/dealer/pre-owned-vehicles', label: '二手车管理', icon: Refresh, permission: 'pre_owned_vehicle:read' },
  { path: '/dealer/leads', label: '线索管理', icon: Tickets, permission: 'sales_lead:read' },
  { path: '/dealer/auctions', label: '拍卖管理', icon: Connection, permission: 'auction:read' },
  { path: '/dealer/flash-sales', label: '新车秒杀管理', icon: Timer, permission: 'flash_sale:read' },
  { path: '/dealer/agent', label: 'AI Agent', icon: MagicStick, permission: 'ai_agent:use', platformVisible: true },
]
const visibleMenu = computed(() => {
  const tenantMenu = auth.isNormalTenant ? menu : menu.filter((item) => item.path === '/dealer/organizations' || item.platformVisible)
  // 权限结果返回前不展示业务入口，避免短暂暴露无权菜单
  return tenantMenu.filter((item) => routeAccess.value[item.path] === true)
})
function logout() { auth.logout(); location.assign('/') }
async function switchTenant(tenantId) { try { await auth.switchTenant(Number(tenantId)); location.assign('/dealer') } catch (error) { notifyError(error) } }
async function loadRouteAccess() {
  if (!route.path.startsWith('/dealer')) return
  // 租户切换期间先清空旧租户的角色动作可见性结果
  routeAccess.value = Object.fromEntries(menu.map((item) => [item.path, false]))
  const checks = await Promise.allSettled(
    menu.map((item) => permissionApi.checkCurrent(item.permission)),
  )
  const next = {}
  checks.forEach((result, index) => {
    if (result.status === 'fulfilled') next[menu[index].path] = result.value?.allowed === true
  })
  routeAccess.value = next
}
async function loadCurrentRoles() {
  try {
    currentRoles.value = await permissionApi.myRoleBindings()
  } catch {
    // 角色摘要仅用于侧栏展示，接口短暂不可用时不影响已通过路由守卫的业务访问。
    currentRoles.value = []
  }
}
async function initialize() {
  try {
    if (!organization.tree.length) await organization.load()
    if (!organization.selectedId && organization.tree[0]) organization.select(organization.tree[0].id)
    await loadRouteAccess()
    await loadCurrentRoles()
  } catch (error) {
    notifyError(error)
  } finally {
    initializing.value = false
  }
}
async function navigate(path) {
  if (path === route.path || navigating.value) return
  navigating.value = true
  try { await router.push({ path }) } finally { navigating.value = false }
}
onMounted(initialize)

// RBAC 菜单只由当前租户中的角色动作决定；组织切换仅影响业务上下文和 ABAC 数据范围
watch(
  () => [auth.user?.tenantId, organization.selectedId],
  () => {
    void loadRouteAccess()
    void loadCurrentRoles()
  }
)
</script>
<template>
  <div v-loading.fullscreen.lock="initializing || navigating" element-loading-text="正在加载管理后台…" class="admin-frame">
    <aside>
      <RouterLink class="admin-brand" to="/"><span>Car</span>Go <small>Console</small></RouterLink>
      <el-menu :key="auth.user?.id || 'anonymous'" :default-active="active" :default-openeds="openGroups" @select="navigate">
        <el-menu-item v-for="item in visibleMenu" :key="item.path" :index="item.path"><el-icon><component :is="item.icon" /></el-icon><span>{{ item.label }}</span></el-menu-item>
        <el-sub-menu v-if="auth.isTenantAdmin && auth.isNormalTenant" index="/dealer/permissions"><template #title><el-icon><Key /></el-icon><span>权限配置器</span></template><el-menu-item index="/dealer/permissions/roles">角色绑定</el-menu-item><el-menu-item index="/dealer/permissions/rbac">RBAC 策略</el-menu-item><el-menu-item index="/dealer/permissions/abac">ABAC 权限包</el-menu-item><el-menu-item index="/dealer/permissions/sensitive-fields">敏感字段</el-menu-item></el-sub-menu>
        <el-menu-item v-if="auth.isPlatformAdmin && auth.isPlatformOverviewTenant" index="/platform/tenants"><el-icon><TenantIcon /></el-icon><span>租户与用户</span></el-menu-item>
        <el-menu-item v-if="auth.isPlatformAdmin && auth.isPlatformOverviewTenant" index="/platform/agent-config"><el-icon><Cpu /></el-icon><span>AI Agent 配置</span></el-menu-item>
        <el-sub-menu v-if="auth.isPlatformAdmin && auth.isPlatformOverviewTenant" index="/platform/business-modeler"><template #title><el-icon><Grid /></el-icon><span>业务建模器</span></template><el-menu-item index="/platform/business-modeler/platform-roles">平台角色</el-menu-item><el-menu-item index="/platform/business-modeler/actions">动作类型</el-menu-item><el-menu-item index="/platform/business-modeler/resources">资源类型</el-menu-item><el-menu-item index="/platform/business-modeler/abac-entities">ABAC 实体字段</el-menu-item><el-menu-item index="/platform/business-modeler/abac-relations">ABAC 父子实体</el-menu-item><el-menu-item index="/platform/business-modeler/abac-capabilities">ABAC 控制组件</el-menu-item></el-sub-menu>
      </el-menu>
      <div class="sidebar-footer">
        <section class="sidebar-account">
          <div class="account-name"><b>{{ displayName }}</b><el-button text size="small" @click="logout">退出</el-button></div>
          <small v-if="auth.user?.fullName">{{ auth.user.username }}</small>
          <div class="account-meta"><span>角色</span><p>{{ roleNames.join('、') || '未分配角色' }}</p></div>
          <div class="account-meta"><span>组织</span><p>{{ organizationNames.join('、') || '未分配组织' }}</p></div>
        </section>
      </div>
    </aside>
    <section class="admin-body">
      <header>
        <div><span class="eyebrow">当前租户</span><el-select :model-value="auth.user?.tenantId" size="small" placeholder="选择租户" @change="switchTenant"><el-option v-for="tenant in auth.user?.tenants || []" :key="tenant.tenantId" :label="tenant.tenantName" :value="tenant.tenantId"/></el-select></div>
        <div class="user-actions"><ThemeToggle /><RouterLink to="/"><el-button text size="small" :icon="House">返回门户</el-button></RouterLink></div>
      </header>
      <main><RouterView :key="route.fullPath" /></main>
    </section>
  </div>
</template>
<style scoped>
.admin-frame { min-height: 100vh; display: grid; grid-template-columns: 224px minmax(0,1fr); }aside { position: sticky; top: 0; height: 100vh; display: flex; flex-direction: column; background: var(--cargo-sidebar); color: var(--cargo-sidebar-text); padding: 18px 12px; }
.admin-brand { color: #fff; font-size: 20px; font-weight: 800; padding: 6px 12px 22px; }.admin-brand span { color: #72a7ff; }.admin-brand small { font-size: 10px; font-weight: 500; opacity: .55; margin-left: 4px; }
.el-menu { border: 0; background: transparent; }.el-menu-item { color: var(--cargo-sidebar-text); border-radius: 8px; margin-bottom: 3px; height: 44px; }.el-menu-item:hover,.el-menu-item.is-active { background: rgba(255,255,255,.09); color: #fff; }
:deep(.el-sub-menu){margin:3px 0 6px}.el-sub-menu :deep(.el-sub-menu__title){height:44px;line-height:44px;color:var(--cargo-sidebar-text);border-radius:8px;padding-left:20px!important;font-size:14px}.el-sub-menu :deep(.el-sub-menu__title:hover),.el-sub-menu.is-opened :deep(.el-sub-menu__title){background:rgba(255,255,255,.07);color:#fff}.el-sub-menu :deep(.el-sub-menu__icon-arrow){color:inherit;opacity:.65}.el-sub-menu :deep(.el-menu){margin:4px 0 2px;padding:3px 0 3px 8px;border-left:1px solid rgba(255,255,255,.15);background:transparent}.el-sub-menu :deep(.el-menu-item){min-width:0;height:34px;line-height:34px;margin:1px 0;padding-left:28px!important;border-radius:6px;color:rgba(232,239,248,.68);font-size:12px}.el-sub-menu :deep(.el-menu-item:hover),.el-sub-menu :deep(.el-menu-item.is-active){background:rgba(114,167,255,.16);color:#fff}.el-sub-menu :deep(.el-menu-item.is-active){box-shadow:inset 2px 0 #72a7ff}
.sidebar-footer{margin-top:auto}.sidebar-account{margin:0 6px;padding:12px;border-top:1px solid rgba(255,255,255,.16);color:var(--cargo-sidebar-text)}.account-name{display:flex;align-items:center;justify-content:space-between;gap:8px}.account-name b{overflow:hidden;font-size:13px;text-overflow:ellipsis;white-space:nowrap}.account-name :deep(.el-button){padding:0;color:rgba(232,239,248,.75)}.sidebar-account>small{display:block;margin-top:3px;color:rgba(232,239,248,.6);font-size:11px}.account-meta{margin-top:10px}.account-meta span{color:rgba(232,239,248,.52);font-size:11px}.account-meta p{margin:2px 0 0;overflow:hidden;color:rgba(255,255,255,.9);font-size:12px;line-height:1.35;text-overflow:ellipsis;white-space:nowrap}.admin-body { min-width: 0; }.admin-body>header { height: 64px; display: flex; justify-content: space-between; align-items: center; padding: 0 28px; background: var(--cargo-surface); border-bottom: 1px solid var(--el-border-color-lighter); }.eyebrow { margin-right: 10px; color: var(--el-text-color-secondary); font-size: 12px; }.user-actions { display:flex; align-items:center; gap:8px; font-size:13px; }.admin-body>main { padding: 28px; }
@media (max-width: 760px) { .admin-frame { grid-template-columns: 64px minmax(0,1fr); }aside { padding-inline: 7px; }.admin-brand { padding-inline: 5px; font-size: 14px; }.admin-brand small,.sidebar-account,.el-menu-item span,.el-sub-menu :deep(.el-sub-menu__title span),.el-sub-menu :deep(.el-sub-menu__icon-arrow),.el-sub-menu :deep(.el-menu){ display:none; }.el-menu-item,.el-sub-menu :deep(.el-sub-menu__title) { padding:0 14px!important; }.admin-body>main { padding:18px 12px; }.eyebrow { display:none; } }
</style>
