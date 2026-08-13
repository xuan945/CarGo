<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { Edit, Plus } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import MockNotice from '@/components/MockNotice.vue'
import { preOwnedApi, vehicleApi } from '@/api/resources'
import { notifyError } from '@/api/http'
import { useOrganizationStore } from '@/stores/organization'
import { currency } from '@/utils/format'
import DetailInfo from '@/components/DetailInfo.vue'

const props = defineProps({ kind: { type: String, required: true } })
const organization = useOrganizationStore()
const loading = ref(false)
const data = ref({ items: [], total: 0 })
const drawer = ref(false)
const reportDialog = ref(false)
const editing = ref(null)
const detailDialog = ref(false)
const detailLoading = ref(false)
const detailData = ref(null)
const filters = reactive({ page: 1, pageSize: 20, status: '' })
const isUsed = computed(() => props.kind === 'preowned')
const title = computed(() => (isUsed.value ? '二手车管理' : '新车管理'))
const newForm = reactive({
  brand: '',
  series: '',
  model: '',
  listedPrice: null,
  organizationId: null,
})
const usedForm = reactive({
  brand: '',
  series: '',
  model: '',
  vin: '',
  listedPrice: null,
  mileageKm: null,
  firstRegistrationDate: '',
  conditionSummary: '',
  organizationId: null,
})
const report = reactive({ conclusion: '', structure: '', appearance: '', inspectedAt: '' })
const api = () => (isUsed.value ? preOwnedApi : vehicleApi)

const flatOrganizations = computed(() => {
  const walk = (nodes = []) => nodes.flatMap((node) => [node, ...walk(node.children || [])])
  return walk(organization.tree)
})
const organizationName = (id) =>
  !id
    ? '未分配'
    : flatOrganizations.value.find((item) => String(item.id) === String(id))?.name ||
      organization.contexts.find((item) => String(item.id) === String(id))?.name ||
      `组织 #${id}`
const currentOrganization = computed(
  () =>
    flatOrganizations.value.find((item) => String(item.id) === String(organization.selectedId)) ||
    organization.contexts.find((item) => String(item.id) === String(organization.selectedId)),
)
const isCurrentNewCarStore = computed(
  () =>
    currentOrganization.value?.orgType === 'STORE' &&
    currentOrganization.value?.storeBusinessType === 'NEW_CAR' &&
    currentOrganization.value?.status === 'ACTIVE',
)
const validNewCarStores = computed(() => {
  const selectedId = organization.selectedId
  if (!selectedId) return []
  const findNode = (nodes = []) => {
    for (const node of nodes) {
      if (String(node.id) === String(selectedId)) return node
      const match = findNode(node.children || [])
      if (match) return match
    }
    return null
  }
  const root = findNode(organization.tree)
  if (!root) return isCurrentNewCarStore.value ? [currentOrganization.value] : []
  const descendants = []
  const walk = (node) => {
    if (
      node.orgType === 'STORE' &&
      node.storeBusinessType === 'NEW_CAR' &&
      node.status === 'ACTIVE'
    )
      descendants.push(node)
    ;(node.children || []).forEach(walk)
  }
  walk(root)
  return descendants
})

function syncNewOrganization() {
  if (editing.value) return
  if (isCurrentNewCarStore.value) newForm.organizationId = currentOrganization.value.id
  else if (
    !validNewCarStores.value.some((item) => String(item.id) === String(newForm.organizationId))
  )
    newForm.organizationId = null
}

async function load() {
  loading.value = true
  try {
    data.value = await api().list({
      ...filters,
      organizationId: organization.selectedId || undefined,
    })
  } finally {
    loading.value = false
  }
}
function open(row) {
  editing.value = row || null
  const form = isUsed.value ? usedForm : newForm
  const selectedOrganizationId =
    organization.selectedId || localStorage.getItem('cargo.organizationId') || null
  Object.assign(
    form,
    row || {
      brand: '',
      series: '',
      model: '',
      listedPrice: null,
      organizationId: selectedOrganizationId,
      ...(isUsed.value
        ? { vin: '', mileageKm: null, firstRegistrationDate: '', conditionSummary: '' }
        : {}),
    },
  )
  if (!row && !isUsed.value) syncNewOrganization()
  drawer.value = true
}
async function openDetail(row) {
  detailLoading.value = true
  detailDialog.value = true
  try { detailData.value = await api().detail(row.id) } catch (error) { detailDialog.value = false; notifyError(error) } finally { detailLoading.value = false }
}
function currentBusinessDate() {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(new Date())
}
function parseInspectionReport(value) {
  if (!value) return {}
  if (typeof value === 'object') return value
  try { return JSON.parse(value) } catch { return {} }
}
async function openReport(row) {
  try {
    // 列表接口不返回完整报告，先读取管理详情，避免编辑时丢失已有字段。
    const detail = await preOwnedApi.detail(row.id)
    editing.value = { ...row, ...detail }
    Object.assign(report, {
      conclusion: '',
      structure: '',
      appearance: '',
      inspectedAt: currentBusinessDate(),
      ...parseInspectionReport(detail.inspectionReportJson),
    })
    reportDialog.value = true
  } catch (error) {
    notifyError(error)
  }
}
async function save() {
  try {
    const form = isUsed.value ? usedForm : newForm
    if (!isUsed.value && !form.organizationId) return ElMessage.warning('请选择所属新车门店')
    if (
      !isUsed.value &&
      !validNewCarStores.value.some((item) => String(item.id) === String(form.organizationId))
    )
      return ElMessage.warning('请选择当前组织范围内已启用的新车门店')
    if (editing.value)
      await api().update(editing.value.id, { ...form, version: editing.value.version })
    else await api().create(form)
    drawer.value = false
    await load()
    ElMessage.success('已保存')
  } catch (error) {
    notifyError(error)
  }
}
async function saveReport() {
  try {
    const updated = await preOwnedApi.updateReport(editing.value.id, { ...report }, editing.value.version)
    // 立即回写新版本，避免同一行后续发布、下架操作仍携带报告更新前的版本号。
    Object.assign(editing.value, updated)
    reportDialog.value = false
    await load()
    ElMessage.success('检测报告已更新')
  } catch (error) {
    notifyError(error)
  }
}
async function publish(row) {
  try {
    await ElMessageBox.confirm('发布后将对外展示，确认继续？', '发布车辆', { type: 'warning' })
    await api().publish(row.id, row.version)
    await load()
    ElMessage.success('车辆已发布')
  } catch (error) {
    if (error !== 'cancel') notifyError(error)
  }
}
async function unpublish(row) {
  try {
    await ElMessageBox.confirm('下架后将退回草稿，并不再对外展示。', '下架车辆', {
      type: 'warning',
    })
    await api().unpublish(row.id, row.version)
    await load()
    ElMessage.success('车辆已下架并退回草稿')
  } catch (error) {
    if (error !== 'cancel') notifyError(error)
  }
}
async function remove(row) {
  try {
    await ElMessageBox.confirm('仅草稿可删除，删除后无法恢复。', '删除车辆草稿', {
      type: 'warning',
    })
    await api().remove(row.id, row.version)
    await load()
    ElMessage.success('车辆草稿已删除')
  } catch (error) {
    if (error !== 'cancel') notifyError(error)
  }
}
watch(
  () => organization.selectedId,
  () => {
    if (!isUsed.value && !editing.value) syncNewOrganization()
  },
)
onMounted(async () => {
  if (!organization.tree.length) await organization.load()
  await load()
})
</script>

<template>
  <div class="page-heading">
    <div>
      <h1>{{ title }}</h1>
      <p>{{ isUsed ? '管理具体单台车源与内嵌检测报告。' : '管理车型信息、草稿与发布状态。' }}</p>
    </div>
    <el-button type="primary" :icon="Plus" @click="open()">{{
      isUsed ? '新建二手车源' : '新建车型'
    }}</el-button>
  </div>
  <MockNotice />
  <section class="surface">
    <div class="toolbar">
      <el-select v-model="filters.status" clearable placeholder="全部状态" @change="load"
        ><el-option label="草稿" value="DRAFT" /><el-option
          label="已发布"
          value="PUBLISHED" /><el-option v-if="isUsed" label="拍卖中" value="AUCTIONING" /></el-select
      ><span class="muted">共 {{ data.total }} 条</span>
    </div>
    <el-table v-loading="loading" :data="data.items"
      ><el-table-column label="车辆" min-width="210"
        ><template #default="{ row }"
          ><b>{{ row.brand }} {{ row.series }}</b>
          <div class="muted">{{ row.model }}</div></template
        ></el-table-column
      ><el-table-column label="所属组织" min-width="180"
        ><template #default="{ row }"
          ><b>{{ organizationName(row.organizationId) }}</b>
          <div v-if="row.organizationId" class="muted">
            组织 ID：{{ row.organizationId }}
          </div></template
        ></el-table-column
      ><el-table-column
        v-if="isUsed"
        prop="conditionSummary"
        label="车况"
        min-width="160"
      /><el-table-column label="挂牌价" width="140"
        ><template #default="{ row }"
          ><span class="money">{{ currency(row.listedPrice) }}</span></template
        ></el-table-column
      ><el-table-column prop="status" label="状态" width="120"
        ><template #default="{ row }"
          ><el-tag :type="row.status === 'AUCTIONING' ? 'warning' : undefined" effect="plain">{{ row.status === 'AUCTIONING' ? '拍卖中' : row.status || 'PUBLISHED' }}</el-tag></template
        ></el-table-column
      ><el-table-column label="操作" width="280"
        ><template #default="{ row }"
          ><el-button link type="info" @click="openDetail(row)">详情</el-button
          >
          ><el-button
            v-if="row.status === 'DRAFT'"
            link
            type="primary"
            :icon="Edit"
            @click="open(row)"
            >编辑</el-button
          ><el-button
            v-if="isUsed && row.status === 'DRAFT'"
            link
            @click="openReport(row)"
            >检测报告</el-button
          ><el-button v-if="row.status === 'DRAFT'" link type="warning" @click="publish(row)"
            >发布</el-button
          ><el-button v-if="row.status === 'PUBLISHED'" link type="warning" @click="unpublish(row)"
            >下架</el-button
          ><el-button v-if="row.status === 'DRAFT'" link type="danger" @click="remove(row)"
            >删除</el-button
          ></template
        ></el-table-column
      ></el-table
    >
  </section>
  <el-dialog v-model="detailDialog" :title="isUsed ? '二手车源详情' : '新车详情'" width="760"><DetailInfo v-loading="detailLoading" :data="detailData" /></el-dialog>
  <el-drawer
    v-model="drawer"
    :title="editing ? '编辑车辆' : isUsed ? '新建二手车源' : '新建车型'"
    size="520"
    ><el-form label-position="top"
      ><div class="form-grid">
        <el-form-item label="品牌"
          ><el-input v-model="(isUsed ? usedForm : newForm).brand" /></el-form-item
        ><el-form-item label="车系"
          ><el-input v-model="(isUsed ? usedForm : newForm).series"
        /></el-form-item>
      </div>
      <el-form-item label="车型"
        ><el-input v-model="(isUsed ? usedForm : newForm).model" /></el-form-item
      ><el-form-item v-if="!isUsed" label="所属新车门店" required
        ><el-select
          v-model="newForm.organizationId"
          filterable
          placeholder="请选择新车门店"
          :disabled="isCurrentNewCarStore"
          style="width: 100%"
          ><el-option
            v-for="item in validNewCarStores"
            :key="item.id"
            :label="item.name"
            :value="item.id"
        /></el-select>
        <div v-if="!validNewCarStores.length" class="form-hint">
          当前组织及子组织暂无已激活的新车门店
        </div></el-form-item
      ><template v-if="isUsed"
        ><el-form-item label="VIN"><el-input v-model="usedForm.vin" maxlength="17" /></el-form-item>
        <div class="form-grid">
          <el-form-item label="里程（km）"
            ><el-input-number v-model="usedForm.mileageKm" :min="0" /></el-form-item
          ><el-form-item label="首次登记"
            ><el-date-picker v-model="usedForm.firstRegistrationDate" value-format="YYYY-MM-DD"
          /></el-form-item>
        </div>
        <el-form-item label="车况摘要"
          ><el-input v-model="usedForm.conditionSummary" type="textarea" /></el-form-item></template
      ><el-form-item label="挂牌价（元）"
        ><el-input-number
          v-model="(isUsed ? usedForm : newForm).listedPrice"
          :min="0"
          :step="1000" /></el-form-item></el-form
    ><template #footer
      ><el-button @click="drawer = false">取消</el-button
      ><el-button type="primary" @click="save">保存</el-button></template
    ></el-drawer
  >
  <el-dialog v-model="reportDialog" title="更新检测报告" width="520"
    ><el-alert
      type="warning"
      :closable="false"
      title="提交后会更新当前检测报告，不创建版本历史"
    /><el-form label-position="top"
      ><el-form-item label="检测结论"><el-input v-model="report.conclusion" /></el-form-item
      ><el-form-item label="结构件"><el-input v-model="report.structure" /></el-form-item
      ><el-form-item label="外观"><el-input v-model="report.appearance" /></el-form-item
      ><el-form-item label="检测日期"
        ><el-date-picker
          v-model="report.inspectedAt"
          value-format="YYYY-MM-DD" /></el-form-item></el-form
    ><template #footer
      ><el-button @click="reportDialog = false">取消</el-button
      ><el-button type="primary" @click="saveReport">提交</el-button></template
    ></el-dialog
  >
</template>

<style scoped>
.toolbar .el-select {
  width: 160px;
}
.toolbar > span {
  margin-left: auto;
  font-size: 12px;
}
.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.el-input-number,
.el-date-editor {
  width: 100% !important;
}
.form-hint {
  margin-top: 4px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
