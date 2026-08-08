<template>
  <el-alert v-if="enabled" class="mock-notice" type="info" :closable="false" show-icon>
    <template #title>当前领域使用契约 Mock，后端服务尚未接入验收网关</template>
  </el-alert>
</template>
<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { isMockDomain } from '@/config/runtime'

const props = defineProps({ domain: { type: String, default: '' } })
const route = useRoute()
const inferredDomain = computed(() => {
  if (props.domain) return props.domain
  if (route.path.includes('organizations')) return 'organization'
  if (route.path.includes('permissions')) return 'permission'
  if (route.path.includes('/platform/tenants')) return 'organization'
  if (route.path.includes('business-modeler')) return 'modeler'
  if (route.path.includes('auctions')) return 'auction'
  if (route.path.includes('flash-sales')) return 'flashSale'
  if (route.path.includes('leads')) return 'lead'
  return 'vehicle'
})
const enabled = computed(() => isMockDomain(inferredDomain.value))
</script>
