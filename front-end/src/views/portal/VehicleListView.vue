<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { Search, ArrowRight } from '@element-plus/icons-vue'
import { portalVehicleApi, portalPreOwnedApi } from '@/api/resources'
import { currency } from '@/utils/format'
import EmptyState from '@/components/EmptyState.vue'
const props = defineProps({ kind: { type: String, default: 'vehicle' } })
const loading = ref(false); const data = ref({ items: [], total: 0 }); const filters = reactive({ keyword: '', brand: '', page: 1, pageSize: 9 })
const isUsed = computed(() => props.kind === 'preowned'); const api = computed(() => isUsed.value ? portalPreOwnedApi : portalVehicleApi)
async function load() {
  loading.value = true
  try {
    const params = { page: filters.page, pageSize: filters.pageSize }
    if (filters.brand) params.brand = filters.brand
    data.value = await api.value.list(params)
  } finally {
    loading.value = false
  }
}
watch(isUsed, () => {
  filters.page = 1
  data.value = { items: [], total: 0 }
  load()
}, { immediate: true })
</script>
<template>
  <section class="catalog-head"><div class="page-shell"><p>公开展销</p><h1>{{ isUsed ? '一车一档的二手车源' : '找到适合你的新车' }}</h1><span>{{ isUsed ? '车况摘要与授权检测信息清楚呈现。' : '按车型和预算筛选在售新车。' }}</span></div></section>
  <section class="page-shell catalog-body"><div class="surface filters"><el-input v-model="filters.keyword" clearable placeholder="搜索品牌、车系或车型" :prefix-icon="Search" @keyup.enter="load" /><el-select v-model="filters.brand" clearable placeholder="全部品牌"><el-option v-for="b in ['Toyota','BMW','Tesla','BYD']" :key="b" :label="b" :value="b" /></el-select><el-button type="primary" @click="load">筛选</el-button><span>{{ data.total }} 个结果</span></div><div v-loading="loading" class="vehicle-grid"><RouterLink v-for="item in data.items" :key="item.id" :to="`/${isUsed ? 'pre-owned-vehicles' : 'vehicles'}/${item.id}`" class="vehicle-card surface"><div class="vehicle-art"><span>{{ item.brand }}</span><small>{{ isUsed ? 'PRE-OWNED' : 'NEW' }}</small></div><div class="vehicle-copy"><small>{{ item.brand }} · {{ item.series }}</small><h2>{{ item.model }}</h2><p v-if="isUsed">{{ item.conditionSummary }}</p><div><strong>{{ currency(item.listedPrice) }}</strong><el-icon><ArrowRight /></el-icon></div></div></RouterLink></div><EmptyState v-if="!loading && !data.items.length" /><el-pagination v-if="data.total > filters.pageSize" v-model:current-page="filters.page" :page-size="filters.pageSize" :total="data.total" layout="prev, pager, next" @change="load" /></section>
</template>
<style scoped>
.catalog-head{padding:55px 0 42px;background:var(--cargo-surface);border-bottom:1px solid var(--el-border-color-lighter)}.catalog-head p{margin:0;color:var(--el-color-primary);font-size:12px;font-weight:700}.catalog-head h1{margin:8px 0;font-size:35px;letter-spacing:-.04em}.catalog-head span{color:var(--el-text-color-secondary)}.catalog-body{padding-block:26px 64px}.filters{display:flex;align-items:center;gap:10px;padding:14px;margin-bottom:18px}.filters .el-input{max-width:330px}.filters .el-select{width:160px}.filters>span{margin-left:auto;color:var(--el-text-color-secondary);font-size:12px}.vehicle-grid{min-height:250px;display:grid;grid-template-columns:repeat(3,1fr);gap:14px}.vehicle-card{overflow:hidden;transition:.2s}.vehicle-card:hover{transform:translateY(-2px);box-shadow:0 10px 30px rgba(30,45,70,.08)}.vehicle-art{height:160px;display:flex;align-items:end;justify-content:space-between;padding:18px;background:linear-gradient(145deg,#e7ebf0,#cfd7e1);color:#364152;font-size:24px;font-weight:800;letter-spacing:-.04em}.vehicle-art small{font-size:9px;letter-spacing:.14em}.vehicle-copy{padding:18px}.vehicle-copy>small{color:var(--el-text-color-secondary)}.vehicle-copy h2{margin:5px 0 10px;font-size:18px}.vehicle-copy p{height:38px;margin:0;color:var(--el-text-color-regular);font-size:13px}.vehicle-copy>div{display:flex;align-items:center;justify-content:space-between;margin-top:17px}.vehicle-copy strong{font-size:18px}.vehicle-copy .el-icon{color:var(--el-color-primary)}.el-pagination{justify-content:center;margin-top:24px}@media(max-width:800px){.vehicle-grid{grid-template-columns:1fr}.filters{align-items:stretch;flex-direction:column}.filters .el-input,.filters .el-select{max-width:none;width:100%}.filters>span{margin:0}}
</style>
