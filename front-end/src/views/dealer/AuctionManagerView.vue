<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import MockNotice from '@/components/MockNotice.vue'
import { auctionApi, preOwnedApi } from '@/api/resources'
import { notifyError } from '@/api/http'
import { useOrganizationStore } from '@/stores/organization'
import { currency, dateTime } from '@/utils/format'
import DetailInfo from '@/components/DetailInfo.vue'

const organization = useOrganizationStore()
const loading = ref(false)
const data = ref({ items: [], total: 0 })
const dialog = ref(false)
const editing = ref(null)
const detailDialog = ref(false)
const detailLoading = ref(false)
const detailData = ref(null)
const status = ref('')
const vehicleOptionsLoading = ref(false)
const vehicleOptions = ref([])
const auctionVehicles = ref({})
const form = reactive({
  preOwnedVehicleId: '',
  startAt: '',
  endAt: '',
  startingPrice: null,
  reservePrice: null,
  minIncrement: 1000,
  extensionThresholdSeconds: 60,
  extensionSeconds: 180,
})
async function openDetail(row) { detailLoading.value = true; detailDialog.value = true; try { detailData.value = await auctionApi.detail(row.id) } catch (error) { detailDialog.value = false; notifyError(error) } finally { detailLoading.value = false } }
async function load() {
  loading.value = true
  try {
    data.value = await auctionApi.list({
      page: 1,
      pageSize: 20,
      organizationId: organization.selectedId || undefined,
      status: status.value || undefined,
    })
    await loadAuctionVehicles(data.value.items || [])
  } finally {
    loading.value = false
  }
}
async function loadAuctionVehicles(auctions) {
  const ids = [...new Set(auctions.map((item) => item.preOwnedVehicleId).filter(Boolean))]
  const responses = await Promise.allSettled(ids.map((id) => preOwnedApi.detail(id)))
  const next = {}
  responses.forEach((response, index) => {
    if (response.status === 'fulfilled') next[ids[index]] = response.value
  })
  auctionVehicles.value = next
}
function auctionVehicle(row) {
  return auctionVehicles.value[row.preOwnedVehicleId]
}
async function loadVehicleOptions() {
  if (!organization.selectedId) {
    vehicleOptions.value = []
    return
  }
  vehicleOptionsLoading.value = true
  try {
    const result = await preOwnedApi.list({
      organizationId: organization.selectedId,
      status: 'PUBLISHED',
      page: 1,
      pageSize: 100,
    })
    vehicleOptions.value = result.items || []
  } catch (error) {
    vehicleOptions.value = []
    notifyError(error)
  } finally {
    vehicleOptionsLoading.value = false
  }
}
function open(row) {
  editing.value = row || null
  Object.assign(
    form,
    row || {
      preOwnedVehicleId: '',
      startAt: '',
      endAt: '',
      startingPrice: null,
      reservePrice: null,
      minIncrement: 1000,
      extensionThresholdSeconds: 60,
      extensionSeconds: 180,
    },
  )
  dialog.value = true
  loadVehicleOptions()
}
async function save() {
  try {
    if (!editing.value && !form.preOwnedVehicleId)
      return ElMessage.warning('请选择已发布的二手车车源')
    const payload = { ...form, preOwnedVehicleId: Number(form.preOwnedVehicleId) }
    if (editing.value)
      await auctionApi.update(editing.value.id, { ...payload, version: editing.value.version })
    else await auctionApi.create(payload)
    dialog.value = false
    await load()
    ElMessage.success(editing.value ? '拍卖草稿已更新' : '拍卖草稿已创建')
  } catch (error) {
    notifyError(error)
  }
}
async function publish(row) {
  try {
    await ElMessageBox.confirm('发布后消费者可在拍卖大厅查看并在开始时间后出价。', '发布拍卖', {
      type: 'warning',
    })
    await auctionApi.publish(row.id, row.version)
    await load()
    ElMessage.success('拍卖已发布')
  } catch (error) {
    if (error !== 'cancel') notifyError(error)
  }
}
async function unpublish(row) {
  try {
    await ElMessageBox.confirm('下架后拍卖将回到草稿状态，消费者无法查看或出价。', '下架拍卖', {
      type: 'warning',
    })
    await auctionApi.unpublish(row.id, row.version)
    await load()
    ElMessage.success('拍卖已下架')
  } catch (error) {
    if (error !== 'cancel') notifyError(error)
  }
}
async function remove(row) {
  try {
    await ElMessageBox.confirm('仅草稿可删除，删除后无法恢复。', '删除拍卖草稿', {
      type: 'warning',
    })
    await auctionApi.remove(row.id)
    await load()
    ElMessage.success('拍卖草稿已删除')
  } catch (error) {
    if (error !== 'cancel') notifyError(error)
  }
}
async function confirmResult(row, confirmed) {
  try {
    await ElMessageBox.confirm(
      confirmed ? '确认后将完成本次成交结果。' : '拒绝后将关闭本次成交结果。',
      confirmed ? '确认成交' : '拒绝成交',
      { type: 'warning' },
    )
    await auctionApi.confirm(row.id, { confirmed, version: row.version })
    await load()
    ElMessage.success(confirmed ? '已确认成交' : '已拒绝成交')
  } catch (error) {
    if (error !== 'cancel') notifyError(error)
  }
}
onMounted(async () => {
  if (!organization.contexts.length) await organization.load()
  await load()
})
</script>

<template>
  <div class="page-heading">
    <div>
      <h1>拍卖管理</h1>
      <p>从已发布二手车创建草稿；拥有发布权限的用户可直接发布、下架和删除。</p>
    </div>
    <el-button type="primary" :icon="Plus" @click="open()">创建拍卖</el-button>
  </div>
  <MockNotice />
  <section class="surface">
    <div class="toolbar">
      <el-select v-model="status" clearable placeholder="全部状态" @change="load"
        ><el-option label="草稿" value="DRAFT" /><el-option
          label="待审核"
          value="PENDING_REVIEW" /><el-option label="未开始" value="SCHEDULED" /><el-option
          label="进行中"
          value="RUNNING" /><el-option label="已结束" value="ENDED" /></el-select
      ><span class="muted">共 {{ data.total }} 条</span>
    </div>
    <el-table v-loading="loading" :data="data.items">
      <el-table-column prop="auctionNo" label="拍卖编号" min-width="160" />
      <el-table-column label="二手车源" min-width="220">
        <template #default="{ row }">
          <template v-if="auctionVehicle(row)">
            <b>{{ auctionVehicle(row).brand }} {{ auctionVehicle(row).series }}</b>
            <div class="muted">{{ auctionVehicle(row).model }}</div>
          </template>
          <span v-else class="muted">二手车源 #{{ row.preOwnedVehicleId }}</span>
        </template>
      </el-table-column>
      ><el-table-column label="当前价" width="130"
        ><template #default="{ row }"
          ><span class="money">{{
            currency(row.currentPrice || row.startingPrice)
          }}</span></template
        ></el-table-column
      ><el-table-column label="保留价" width="130"
        ><template #default="{ row }"
          ><span class="money">{{ row.reservePrice == null ? '***' : currency(row.reservePrice) }}</span></template
        ></el-table-column
      ><el-table-column label="结束时间" min-width="170"
        ><template #default="{ row }">{{ dateTime(row.endAt) }}</template></el-table-column
      ><el-table-column prop="status" label="状态" width="130"
        ><template #default="{ row }"
          ><el-tag effect="plain">{{ row.status }}</el-tag></template
        ></el-table-column
      ><el-table-column label="操作" width="300"
        ><template #default="{ row }"
          ><el-button link type="info" @click="openDetail(row)">详情</el-button
          >
          ><el-button v-if="row.status === 'DRAFT'" link type="primary" @click="open(row)"
            >编辑</el-button
          ><el-button v-if="row.status === 'DRAFT'" link type="success" @click="publish(row)"
            >发布</el-button
          ><el-button v-if="row.status === 'DRAFT'" link type="danger" @click="remove(row)"
            >删除</el-button
          ><el-button
            v-if="row.status === 'SCHEDULED' || row.status === 'RUNNING'"
            link
            type="warning"
            @click="unpublish(row)"
            >下架</el-button
          ><template v-if="row.status === 'SETTLING'"
            ><el-button link type="success" @click="confirmResult(row, true)">确认成交</el-button
            ><el-button link type="danger" @click="confirmResult(row, false)"
              >拒绝成交</el-button
            ></template
          ></template
        ></el-table-column
      ></el-table
    >
  </section>
  <el-dialog v-model="detailDialog" title="拍卖详情" width="760"><DetailInfo v-loading="detailLoading" :data="detailData" /></el-dialog>
  <el-dialog v-model="dialog" :title="editing ? '编辑拍卖草稿' : '创建拍卖草稿'" width="560"
    ><el-alert
      v-if="editing"
      type="warning"
      :closable="false"
      title="保存时携带当前 version；冲突不会自动覆盖"
    /><el-form label-position="top"
      ><el-form-item label="已发布二手车源"
        ><el-select
          v-model="form.preOwnedVehicleId"
          filterable
          :loading="vehicleOptionsLoading"
          :disabled="Boolean(editing)"
          placeholder="输入编号、品牌、车系或车型搜索"
          style="width: 100%"
          ><el-option
            v-for="vehicle in vehicleOptions"
            :key="vehicle.id"
            :value="vehicle.id"
            :label="`#${vehicle.id} · ${vehicle.brand} ${vehicle.series} ${vehicle.model}`"
            ><span>{{ vehicle.brand }} {{ vehicle.series }} {{ vehicle.model }}</span
            ><span class="vehicle-option-meta"
              >#{{ vehicle.id }} · {{ currency(vehicle.listedPrice) }}</span
            ></el-option
          ></el-select
        ></el-form-item
      >
      <div class="two">
        <el-form-item label="开始时间"
          ><el-date-picker
            v-model="form.startAt"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ssZ" /></el-form-item
        ><el-form-item label="结束时间"
          ><el-date-picker
            v-model="form.endAt"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ssZ" /></el-form-item
        ><el-form-item label="起拍价"
          ><el-input-number v-model="form.startingPrice" :min="0" /></el-form-item
        ><el-form-item label="保留价（仅卖方可见）"
          ><el-input-number v-model="form.reservePrice" :min="0" /></el-form-item
        ><el-form-item label="最小加价"
          ><el-input-number v-model="form.minIncrement" :min="1" /></el-form-item
        ><el-form-item label="延时（秒）"
          ><el-input-number v-model="form.extensionSeconds" :min="0"
        /></el-form-item></div></el-form
    ><template #footer
      ><el-button @click="dialog = false">取消</el-button
      ><el-button type="primary" @click="save">保存草稿</el-button></template
    ></el-dialog
  >
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
.toolbar .el-select {
  width: 160px;
}
.toolbar .muted {
  margin-left: auto;
}
.two {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.el-input-number,
.el-date-editor {
  width: 100% !important;
}
.vehicle-option-meta {
  float: right;
  margin-left: 18px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
