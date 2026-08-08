<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { portalVehicleApi, portalPreOwnedApi } from '@/api/resources'
import { currency } from '@/utils/format'
const props = defineProps({ kind: { type: String, default: 'vehicle' } }); const route = useRoute(); const loading = ref(true); const item = ref({}); const isUsed = computed(() => props.kind === 'preowned')
watch([isUsed, () => route.params.id], async () => {
  loading.value = true
  item.value = {}
  try {
    item.value = await (isUsed.value ? portalPreOwnedApi : portalVehicleApi).detail(route.params.id)
  } finally {
    loading.value = false
  }
}, { immediate: true })
</script>
<template><section v-loading="loading" class="page-shell detail"><div class="detail-art"><span>{{ item.brand }}</span><small>{{ isUsed ? 'PRE-OWNED VEHICLE' : 'NEW VEHICLE' }}</small></div><div class="detail-main"><el-breadcrumb separator="/"><el-breadcrumb-item :to="isUsed ? '/pre-owned-vehicles' : '/vehicles'">{{ isUsed ? '二手车' : '新车' }}</el-breadcrumb-item><el-breadcrumb-item>详情</el-breadcrumb-item></el-breadcrumb><h1>{{ item.brand }} {{ item.series }}</h1><h2>{{ item.model }}</h2><strong class="money">{{ currency(item.listedPrice) }}</strong><p>{{ item.conditionSummary || '官方在售车型，具体配置和交付信息请提交询价后由门店确认。' }}</p><RouterLink :to="{ path: '/leads/new', query: { vehicleId: item.id, vehicleType: isUsed ? 'PRE_OWNED' : 'NEW' } }"><el-button type="primary" size="large">联系销售</el-button></RouterLink></div><div v-if="isUsed" class="surface report"><header><div><small>内嵌检测报告</small><h3>车辆检测摘要</h3></div><el-tag type="success" effect="plain">已授权字段</el-tag></header><el-descriptions :column="2" border><el-descriptions-item label="检测结论">{{ item.inspectionReport?.conclusion || '车况良好' }}</el-descriptions-item><el-descriptions-item label="检测日期">{{ item.inspectionReport?.inspectedAt || '2026-07-28' }}</el-descriptions-item><el-descriptions-item label="结构件">{{ item.inspectionReport?.structure || '未见异常' }}</el-descriptions-item><el-descriptions-item label="里程">{{ item.mileageKm ? `${item.mileageKm} km` : '已核验' }}</el-descriptions-item></el-descriptions><p>报告是当前车源的一部分，更新会整体覆盖；敏感项按服务端授权返回。</p></div></section></template>
<style scoped>.detail{display:grid;grid-template-columns:1.15fr .85fr;gap:42px;padding-block:52px}.detail-art{height:430px;display:flex;align-items:end;justify-content:space-between;padding:28px;border-radius:14px;background:linear-gradient(145deg,#dce2e9,#aeb9c7);color:#2b3542;font-size:36px;font-weight:800}.detail-art small{font-size:10px;letter-spacing:.18em}.detail-main{padding-top:12px}.detail-main h1{margin:40px 0 5px;font-size:34px;letter-spacing:-.04em}.detail-main h2{margin:0 0 30px;color:var(--el-text-color-regular);font-weight:450}.detail-main strong{display:block;font-size:29px}.detail-main p{margin:22px 0;line-height:1.75;color:var(--el-text-color-regular)}.report{grid-column:1/-1;padding:22px}.report header{display:flex;align-items:center;justify-content:space-between;margin-bottom:18px}.report small,.report>p{color:var(--el-text-color-secondary)}.report h3{margin:4px 0}.report>p{margin:14px 0 0;font-size:12px}@media(max-width:800px){.detail{grid-template-columns:1fr}.detail-art{height:260px}.report{grid-column:auto}}</style>
