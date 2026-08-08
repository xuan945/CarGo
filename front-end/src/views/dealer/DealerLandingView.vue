<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { permissionApi } from '@/api/resources'
import { useAuthStore } from '@/stores/auth'
import { useOrganizationStore } from '@/stores/organization'

const router = useRouter()
const auth = useAuthStore()
const organization = useOrganizationStore()
const resolving = ref(true)
const unavailable = ref(false)

const destinations = [
  { path: '/dealer/organizations', permission: 'organization:read' },
  { path: '/dealer/vehicles', permission: 'vehicle:read' },
  { path: '/dealer/pre-owned-vehicles', permission: 'pre_owned_vehicle:read' },
  { path: '/dealer/leads', permission: 'sales_lead:read' },
  { path: '/dealer/auctions', permission: 'auction:read' },
  { path: '/dealer/flash-sales', permission: 'flash_sale:read' },
]

onMounted(async () => {
  try {
    if (!organization.contexts.length) await organization.load()
    const contextIsValid = organization.contexts.some((item) => String(item.id) === String(organization.selectedId))
    if (!contextIsValid) organization.select(organization.contexts[0]?.id || (auth.isPlatformAdmin ? organization.tree[0]?.id : ''))
    const organizationId = Number(organization.selectedId)
    if (!Number.isInteger(organizationId) || organizationId <= 0) return router.replace('/403')
    const checks = await Promise.allSettled(destinations.map((item) => permissionApi.checkCurrent(item.permission, organizationId)))
    const allowed = destinations.find((item, index) => checks[index].status === 'fulfilled' && checks[index].value?.allowed === true)
    if (allowed) return router.replace(allowed.path)
    if (checks.every((item) => item.status === 'fulfilled')) return router.replace('/403')
    unavailable.value = true
    ElMessage.error('暂时无法确认页面权限，请稍后重试。')
  } finally {
    resolving.value = false
  }
})
</script>

<template>
  <div v-loading="resolving" class="landing-state">
    <el-empty v-if="unavailable" description="暂时无法加载可访问的管理页面" />
  </div>
</template>

<style scoped>
.landing-state { min-height: 320px; }
</style>
