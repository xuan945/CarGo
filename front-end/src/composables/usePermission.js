import { useAuthStore } from '@/stores/auth'

const demoActions = new Set(['vehicle:create', 'vehicle:update', 'preowned:create', 'preowned:update', 'sales_lead:read', 'sales_lead:follow', 'auction:create', 'organization:read', 'member:read', 'permission:read'])

export function usePermission() {
  const auth = useAuthStore()
  const can = (action) => auth.isPlatformAdmin || demoActions.has(action)
  return { can }
}
