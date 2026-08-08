<script setup>
import { computed } from 'vue'
import { currency, dateTime } from '@/utils/format'

const props = defineProps({ data: { type: Object, default: null } })
const labels = {
  id: '编号', auctionNo: '拍卖编号', vehicleId: '新车源 ID', preOwnedVehicleId: '二手车源 ID',
  organizationId: '所属组织 ID', brand: '品牌', series: '车系', model: '车型', vin: 'VIN',
  listedPrice: '挂牌价', acquisitionCost: '收车成本', acquisition_cost: '收车成本', conditionSummary: '车况摘要', mileageKm: '里程（km）', firstRegistrationDate: '首次登记',
  title: '活动标题', fixedPrice: '固定价格', totalStock: '总库存', remainingStock: '剩余库存', soldStock: '已售库存',
  startingPrice: '起拍价', reservePrice: '保留价', currentPrice: '当前价', minIncrement: '最小加价',
  startAt: '开始时间', endAt: '结束时间', extensionThresholdSeconds: '延时触发阈值（秒）', extensionSeconds: '延时时长（秒）',
  auctionType: '拍卖类型', status: '状态', bidVersion: '出价版本', version: '数据版本', leading: '当前用户领先',
  createdAt: '创建时间', updatedAt: '更新时间', createdBy: '创建人 ID', tenantId: '租户 ID', vehicleType: '车源类型',
}
const dateKeys = new Set(['startAt', 'endAt', 'createdAt', 'updatedAt'])
const display = (key, value) => {
  if (value == null || value === '') return '—'
  if (dateKeys.has(key)) return dateTime(value)
  if (['listedPrice', 'fixedPrice', 'startingPrice', 'reservePrice', 'currentPrice', 'minIncrement'].includes(key)) return currency(value)
  if (typeof value === 'boolean') return value ? '是' : '否'
  return String(value)
}
const entries = computed(() => Object.entries(props.data || {}).filter(([key, value]) => key !== 'vinHash' && key !== 'vin_hash' && value !== undefined && value !== null && typeof value !== 'object'))
const nested = computed(() => Object.entries(props.data || {}).filter(([, value]) => value && typeof value === 'object'))
const label = (key) => labels[key] || key
</script>

<template>
  <el-empty v-if="!data" description="暂无详情" />
  <div v-else class="detail-info">
    <el-descriptions :column="2" border size="small">
      <el-descriptions-item v-for="([key, value]) in entries" :key="key" :label="label(key)">{{ display(key, value) }}</el-descriptions-item>
    </el-descriptions>
    <section v-for="([key, value]) in nested" :key="key" class="detail-nested">
      <h4>{{ label(key) }}</h4>
      <el-table v-if="Array.isArray(value)" :data="value" size="small" border>
        <el-table-column v-for="column in (value[0] && typeof value[0] === 'object' ? Object.keys(value[0]) : [])" :key="column" :prop="column" :label="label(column)" min-width="140" />
        <el-table-column v-if="!value.length" label="内容"><template #default><span class="muted">暂无记录</span></template></el-table-column>
      </el-table>
      <DetailInfo v-else :data="value" />
    </section>
  </div>
</template>

<style scoped>
.detail-info{max-height:62vh;overflow:auto}.detail-nested{margin-top:18px}.detail-nested h4{margin:0 0 8px}.muted{color:var(--el-text-color-secondary)}
</style>
