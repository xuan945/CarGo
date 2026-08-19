import { createRouter, createWebHistory } from 'vue-router'
import { notifyError } from '@/api/http'
import { permissionApi } from '@/api/resources'
import { useAuthStore } from '@/stores/auth'
import { useOrganizationStore } from '@/stores/organization'

const routes = [
  {
    path: '/', component: () => import('@/layouts/PortalLayout.vue'), meta: { appDomain: 'portal' },
    children: [
      { path: '', name: 'home', component: () => import('@/views/portal/HomeView.vue'), meta: { title: '首页', requiresAuth: false, appDomain: 'portal', requiredPermissions: [] } },
      { path: 'vehicles', name: 'vehicles', component: () => import('@/views/portal/VehicleListView.vue'), meta: { title: '新车展厅', requiresAuth: false, appDomain: 'portal', requiredPermissions: [] } },
      { path: 'vehicles/:id', component: () => import('@/views/portal/VehicleDetailView.vue'), meta: { title: '新车详情', requiresAuth: false, appDomain: 'portal', requiredPermissions: [] } },
      { path: 'pre-owned-vehicles', name: 'preowned', component: () => import('@/views/portal/VehicleListView.vue'), meta: { title: '二手车源', requiresAuth: false, appDomain: 'portal', requiredPermissions: [] }, props: { kind: 'preowned' } },
      { path: 'pre-owned-vehicles/:id', component: () => import('@/views/portal/VehicleDetailView.vue'), meta: { title: '二手车详情', requiresAuth: false, appDomain: 'portal', requiredPermissions: [] }, props: { kind: 'preowned' } },
      { path: 'leads/new', component: () => import('@/views/portal/LeadFormView.vue'), meta: { title: '询价预约', requiresAuth: false, appDomain: 'portal', requiredPermissions: [] } },
      { path: 'auctions', component: () => import('@/views/portal/AuctionListView.vue'), meta: { title: '拍卖大厅', requiresAuth: false, appDomain: 'portal', requiredPermissions: [] } },
      { path: 'auctions/:id', component: () => import('@/views/portal/AuctionRoomView.vue'), meta: { title: '竞拍室', requiresAuth: false, appDomain: 'portal', requiredPermissions: [] } },
      { path: 'flash-sales', component: () => import('@/views/portal/FlashSaleListView.vue'), meta: { title: '新车秒杀', requiresAuth: false, appDomain: 'portal', requiredPermissions: [] } },
    ],
  },
  { path: '/login', component: () => import('@/views/auth/LoginView.vue'), meta: { title: '登录', requiresAuth: false, appDomain: 'auth', requiredPermissions: [] } },
  { path: '/tenant-unassigned', component: () => import('@/views/auth/TenantUnassignedView.vue'), meta: { title: '尚未分配租户', requiresAuth: true, allowsUnscopedAccount: true, appDomain: 'auth', requiredPermissions: [] } },
  { path: '/customer-login', component: () => import('@/views/auth/CustomerLoginView.vue'), meta: { title: '买家登录', requiresAuth: false, appDomain: 'auth', requiredPermissions: [] } },
  {
    path: '/dealer', component: () => import('@/layouts/AdminLayout.vue'), meta: { requiresAuth: true, appDomain: 'dealer' },
    children: [
      { path: '', redirect: '/dealer/organizations' },
      { path: 'organizations', component: () => import('@/views/dealer/OrganizationView.vue'), meta: { title: '组织与成员', requiresAuth: true, appDomain: 'dealer', requiredPermissions: ['organization:read'] } },
      { path: 'vehicles', component: () => import('@/views/dealer/ResourceManagerView.vue'), props: { kind: 'vehicle' }, meta: { title: '新车管理', requiresAuth: true, appDomain: 'dealer', normalTenantOnly: true, requiredPermissions: ['vehicle:read'] } },
      { path: 'pre-owned-vehicles', component: () => import('@/views/dealer/ResourceManagerView.vue'), props: { kind: 'preowned' }, meta: { title: '二手车管理', requiresAuth: true, appDomain: 'dealer', normalTenantOnly: true, requiredPermissions: ['pre_owned_vehicle:read'] } },
      { path: 'leads', component: () => import('@/views/dealer/LeadManagerView.vue'), meta: { title: '线索管理', requiresAuth: true, appDomain: 'dealer', normalTenantOnly: true, requiredPermissions: ['sales_lead:read'] } },
      { path: 'auctions', component: () => import('@/views/dealer/AuctionManagerView.vue'), meta: { title: '拍卖管理', requiresAuth: true, appDomain: 'dealer', normalTenantOnly: true, requiredPermissions: ['auction:read'] } },
      { path: 'flash-sales', component: () => import('@/views/dealer/FlashSaleManagerView.vue'), meta: { title: '新车秒杀管理', requiresAuth: true, appDomain: 'dealer', normalTenantOnly: true, requiredPermissions: ['flash_sale:read'] } },
      { path: 'agent', component: () => import('@/views/dealer/AgentWorkspaceView.vue'), props: { mode: 'workspace' }, meta: { title: 'AI Agent', requiresAuth: true, appDomain: 'dealer', requiredPermissions: ['ai_agent:use'] } },
      { path: 'permissions', redirect: '/dealer/permissions/roles' },
      { path: 'permissions/roles', component: () => import('@/views/dealer/PermissionCenterView.vue'), props: { section: 'roles' }, meta: { title: '角色绑定', requiresAuth: true, appDomain: 'dealer', tenantAdmin: true, normalTenantOnly: true } },
      { path: 'permissions/rbac', component: () => import('@/views/dealer/PermissionCenterView.vue'), props: { section: 'rbac' }, meta: { title: 'RBAC 权限策略', requiresAuth: true, appDomain: 'dealer', tenantAdmin: true, normalTenantOnly: true } },
      { path: 'permissions/abac', component: () => import('@/views/dealer/PermissionCenterView.vue'), props: { section: 'abac' }, meta: { title: 'ABAC 权限包', requiresAuth: true, appDomain: 'dealer', tenantAdmin: true, normalTenantOnly: true } },
      { path: 'permissions/sensitive-fields', component: () => import('@/views/dealer/PermissionCenterView.vue'), props: { section: 'sensitive' }, meta: { title: '敏感字段配置', requiresAuth: true, appDomain: 'dealer', tenantAdmin: true, normalTenantOnly: true } },
    ],
  },
  {
    path: '/platform', component: () => import('@/layouts/AdminLayout.vue'), meta: { requiresAuth: true, appDomain: 'platform', platformAdmin: true },
    children: [
      { path: 'tenants', component: () => import('@/views/platform/TenantProvisionView.vue'), meta: { title: '租户与用户', requiresAuth: true, appDomain: 'platform', platformAdmin: true, platformOverviewOnly: true, requiredPermissions: ['platform:tenant:create'] } },
      { path: 'business-modeler', redirect: '/platform/business-modeler/platform-roles' },
      { path: 'business-modeler/platform-roles', component: () => import('@/views/platform/BusinessModelerView.vue'), props: { section: 'roles' }, meta: { title: '平台角色模板', requiresAuth: true, appDomain: 'platform', platformAdmin: true, platformOverviewOnly: true, requiredPermissions: ['business_model:manage'] } },
      { path: 'business-modeler/actions', component: () => import('@/views/platform/BusinessModelerView.vue'), props: { section: 'actions' }, meta: { title: '动作类型', requiresAuth: true, appDomain: 'platform', platformAdmin: true, platformOverviewOnly: true, requiredPermissions: ['business_model:manage'] } },
      { path: 'business-modeler/resources', component: () => import('@/views/platform/BusinessModelerView.vue'), props: { section: 'resources' }, meta: { title: '资源类型', requiresAuth: true, appDomain: 'platform', platformAdmin: true, platformOverviewOnly: true, requiredPermissions: ['business_model:manage'] } },
      { path: 'business-modeler/abac-entities', component: () => import('@/views/platform/BusinessModelerView.vue'), props: { section: 'entities' }, meta: { title: 'ABAC 实体字段', requiresAuth: true, appDomain: 'platform', platformAdmin: true, platformOverviewOnly: true, requiredPermissions: ['business_model:manage'] } },
      { path: 'business-modeler/abac-relations', component: () => import('@/views/platform/BusinessModelerView.vue'), props: { section: 'relations' }, meta: { title: 'ABAC 父子实体', requiresAuth: true, appDomain: 'platform', platformAdmin: true, platformOverviewOnly: true, requiredPermissions: ['business_model:manage'] } },
      { path: 'business-modeler/abac-capabilities', component: () => import('@/views/platform/BusinessModelerView.vue'), props: { section: 'capabilities' }, meta: { title: 'ABAC 控制组件', requiresAuth: true, appDomain: 'platform', platformAdmin: true, platformOverviewOnly: true, requiredPermissions: ['business_model:manage'] } },
      { path: 'agent-config', component: () => import('@/views/dealer/AgentWorkspaceView.vue'), props: { mode: 'config' }, meta: { title: 'AI Agent 配置', requiresAuth: true, appDomain: 'platform', platformAdmin: true, platformOverviewOnly: true } },
    ],
  },
  { path: '/403', component: () => import('@/views/errors/ErrorView.vue'), props: { code: '403' }, meta: { title: '无权访问', requiresAuth: false, appDomain: 'error', requiredPermissions: [] } },
  { path: '/:pathMatch(.*)*', component: () => import('@/views/errors/ErrorView.vue'), props: { code: '404' }, meta: { title: '页面不存在', requiresAuth: false, appDomain: 'error', requiredPermissions: [] } },
]

const router = createRouter({ history: createWebHistory(), routes, scrollBehavior: () => ({ top: 0 }) })
router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (to.meta.requiresAuth && !auth.isAuthenticated) return { path: '/login', query: { redirect: to.fullPath } }
  // 未加入任何租户的账号只能停留在租户待分配页，不进入业务后台。
  if (to.meta.requiresAuth && !to.meta.allowsUnscopedAccount && !auth.hasTenantContext) return '/tenant-unassigned'
  if (to.path === '/tenant-unassigned' && auth.hasTenantContext) return '/dealer'
  if (to.meta.platformAdmin && !auth.isPlatformAdmin) return '/403'
  if (to.meta.tenantAdmin && !auth.isTenantAdmin) return '/403'
  if (to.meta.platformOverviewOnly && !auth.isPlatformOverviewTenant) return '/403'
  if (to.meta.normalTenantOnly && !auth.isNormalTenant) return '/403'
  const requiredPermissions = to.meta.requiredPermissions || []
  if (to.meta.appDomain === 'dealer' && requiredPermissions.length) {
    const organization = useOrganizationStore()
    try {
      if (!organization.contexts.length) await organization.load()
      const contextIsValid = organization.contexts.some((item) => String(item.id) === String(organization.selectedId))
      if (!contextIsValid) organization.select(organization.contexts[0]?.id || (auth.isPlatformAdmin ? organization.tree[0]?.id : ''))
      const checks = await Promise.all(
        requiredPermissions.map((code) => permissionApi.checkCurrent(code)),
      )
      if (!checks.every((result) => result?.allowed === true)) return '/403'
    } catch (error) {
      notifyError(error)
      return false
    }
  }
  document.title = `${to.meta.title || 'CarGo'} · CarGo`
})
export default router
