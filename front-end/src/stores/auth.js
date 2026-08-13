import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { authApi } from '@/api/auth'
import { session } from '@/api/session'

export const useAuthStore = defineStore('auth', () => {
  const user = ref(JSON.parse(sessionStorage.getItem('cargo.user') || 'null'))
  const isAuthenticated = computed(() => Boolean(user.value && (session.getAccessToken() || session.getRefreshToken())))
  const hasTenantContext = computed(() => Number(user.value?.tenantId) > 0)
  const isPlatformAdmin = computed(() => user.value?.platformSuperAdmin === true)
  const isTenantAdmin = computed(() => isPlatformAdmin.value || user.value?.tenantSuperAdmin === true)
  const currentTenant = computed(() => (user.value?.tenants || []).find((tenant) => tenant.tenantId === user.value?.tenantId))
  const isPlatformOverviewTenant = computed(() => currentTenant.value?.tenantType === 'PLATFORM_OVERVIEW')
  const isNormalTenant = computed(() => currentTenant.value?.tenantType === 'NORMAL')

  function save(payload) {
    user.value = payload.user
    session.setAccessToken(payload.accessToken)
    session.setRefreshToken(payload.refreshToken)
    sessionStorage.setItem('cargo.user', JSON.stringify(payload.user))
  }
  async function login(credentials) { const data = await authApi.login(credentials); save(data); return data }
  async function refresh() { const data = await authApi.refresh({ refreshToken: session.getRefreshToken() }); save(data); return data }
  async function switchTenant(tenantId) { const data = await authApi.switchTenant({ refreshToken: session.getRefreshToken(), tenantId }); save(data); return data }
  function logout() { user.value = null; session.clear(); sessionStorage.removeItem('cargo.user') }
  return { user, isAuthenticated, hasTenantContext, isPlatformAdmin, isTenantAdmin, isPlatformOverviewTenant, isNormalTenant, login, refresh, switchTenant, logout }
})
