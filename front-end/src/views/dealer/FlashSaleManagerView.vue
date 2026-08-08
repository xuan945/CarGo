<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import MockNotice from '@/components/MockNotice.vue'
import { flashSaleApi, vehicleApi } from '@/api/resources'
import { notifyError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { useOrganizationStore } from '@/stores/organization'
import { currency, dateTime } from '@/utils/format'
import DetailInfo from '@/components/DetailInfo.vue'

const organization = useOrganizationStore()
const auth = useAuthStore()
const loading = ref(false)
const submitting = ref(false)
const data = ref([])
const dialog = ref(false)
const editing = ref(null)
const detailDialog = ref(false)
const detailLoading = ref(false)
const detailData = ref(null)
const vehicleOptionsLoading = ref(false)
const vehicleOptions = ref([])
const form = reactive({
  vehicleId: null,
  title: '',
  fixedPrice: null,
  totalStock: 1,
  startAt: '',
  endAt: '',
})
async function openDetail(row) { detailLoading.value = true; detailDialog.value = true; try { detailData.value = await flashSaleApi.managedDetail(row.id) } catch (error) { detailDialog.value = false; notifyError(error) } finally { detailLoading.value = false } }

async function load() {
  if (!organization.selectedId) {
    data.value = []
    return
  }
  loading.value = true
  try {
    data.value = await flashSaleApi.managedList(organization.selectedId)
  } catch (error) {
    data.value = []
    notifyError(error)
  } finally {
    loading.value = false
  }
}

function resetForm() {
  Object.assign(form, {
    vehicleId: null,
    title: '',
    fixedPrice: null,
    totalStock: 1,
    startAt: '',
    endAt: '',
  })
}

function open(row) {
  editing.value = row || null
  if (row)
    Object.assign(form, {
      vehicleId: row.vehicleId,
      title: row.title,
      fixedPrice: row.fixedPrice,
      totalStock: row.totalStock ?? row.remainingStock,
      startAt: row.startAt,
      endAt: row.endAt,
    })
  else resetForm()
  dialog.value = true
  loadVehicleOptions()
}

async function loadVehicleOptions() {
  if (!organization.selectedId) {
    vehicleOptions.value = []
    return
  }
  vehicleOptionsLoading.value = true
  try {
    const result = await vehicleApi.list({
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

async function save() {
  if (!organization.selectedId) return ElMessage.warning('请先选择组织节点')
  if (submitting.value) return
  try {
    if (!form.vehicleId || !form.title || !form.fixedPrice || !form.startAt || !form.endAt)
      return ElMessage.warning('请完整填写秒杀活动信息')
    submitting.value = true
    if (editing.value)
      await flashSaleApi.update(editing.value.id, {
        title: form.title,
        fixedPrice: form.fixedPrice,
        totalStock: form.totalStock,
        startAt: form.startAt,
        endAt: form.endAt,
        version: editing.value.version,
      })
    else
      await flashSaleApi.create({
        tenantId: Number(auth.user?.tenantId),
        organizationId: Number(organization.selectedId),
        ...form,
      })
    dialog.value = false
    ElMessage.success(editing.value ? '秒杀活动已更新' : '秒杀活动草稿已创建')
    await load()
  } catch (error) {
    notifyError(error)
  } finally {
    submitting.value = false
  }
}

async function publish(row) {
  try {
    await ElMessageBox.confirm('发布后消费者即可在活动时间内抢购，确认继续？', '发布秒杀活动', {
      type: 'warning',
    })
    await flashSaleApi.publish(row.id, row.version)
    await load()
    ElMessage.success('秒杀活动已发布')
  } catch (error) {
    if (error !== 'cancel') notifyError(error)
  }
}

async function unpublish(row) {
  try {
    await ElMessageBox.confirm('下架后活动将回到草稿状态，确认继续？', '下架秒杀活动', {
      type: 'warning',
    })
    await flashSaleApi.unpublish(row.id, row.version)
    await load()
    ElMessage.success('秒杀活动已下架')
  } catch (error) {
    if (error !== 'cancel') notifyError(error)
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm('仅无订单草稿可删除，删除后无法恢复。', '删除秒杀活动', {
      type: 'warning',
    })
    await flashSaleApi.remove(row.id)
    await load()
    ElMessage.success('秒杀活动已删除')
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
      <h1>新车秒杀管理</h1>
      <p>创建、发布、下架和删除新车限时秒杀活动。</p>
    </div>
    <el-button type="primary" :icon="Plus" @click="open()">创建秒杀活动</el-button>
  </div>
  <MockNotice />
  <section class="surface">
    <el-table v-loading="loading" :data="data" empty-text="当前组织暂无秒杀活动"
      ><el-table-column label="活动" min-width="220"
        ><template #default="{ row }"
          ><b>{{ row.title }}</b>
          <div class="muted">新车 #{{ row.vehicleId }}</div></template
        ></el-table-column
      ><el-table-column label="固定价格" width="130"
        ><template #default="{ row }"
          ><span class="money">{{ currency(row.fixedPrice) }}</span></template
        ></el-table-column
      ><el-table-column prop="remainingStock" label="剩余库存" width="110" /><el-table-column
        label="活动时间"
        min-width="250"
        ><template #default="{ row }"
          >{{ dateTime(row.startAt) }} 至 {{ dateTime(row.endAt) }}</template
        ></el-table-column
      ><el-table-column prop="status" label="状态" width="120"
        ><template #default="{ row }"
          ><el-tag effect="plain">{{ row.status }}</el-tag></template
        ></el-table-column
      ><el-table-column label="操作" width="290" fixed="right"
        ><template #default="{ row }"
          ><el-button link type="info" @click="openDetail(row)">详情</el-button
          >
          ><el-button v-if="row.status === 'DRAFT'" link type="primary" @click="open(row)"
            >编辑</el-button
          ><el-button v-if="row.status === 'DRAFT'" link type="success" @click="publish(row)"
            >发布</el-button
          ><el-button v-if="row.status === 'DRAFT'" link type="danger" @click="remove(row)"
            >删除</el-button
          ><el-button v-if="row.status === 'PUBLISHED'" link type="warning" @click="unpublish(row)"
            >下架</el-button
          ></template
        ></el-table-column
      ></el-table
    >
  </section>
  <el-dialog v-model="detailDialog" title="新车秒杀详情" width="760"><DetailInfo v-loading="detailLoading" :data="detailData" /></el-dialog>
  <el-dialog v-model="dialog" :title="editing ? '编辑秒杀活动草稿' : '创建秒杀活动草稿'" width="560"
    ><el-form label-position="top"
      ><el-form-item label="已发布新车车源"
        ><el-select
          v-model="form.vehicleId"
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
      ><el-form-item label="活动标题"
        ><el-input v-model="form.title" maxlength="128"
      /></el-form-item>
      <div class="two">
        <el-form-item label="固定价格"
          ><el-input-number v-model="form.fixedPrice" :min="0.01" :precision="2" /></el-form-item
        ><el-form-item label="总库存"
          ><el-input-number v-model="form.totalStock" :min="1" :precision="0" /></el-form-item
        ><el-form-item label="开始时间"
          ><el-date-picker
            v-model="form.startAt"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ssZ" /></el-form-item
        ><el-form-item label="结束时间"
          ><el-date-picker v-model="form.endAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ssZ"
        /></el-form-item></div></el-form
    ><template #footer
      ><el-button :disabled="submitting" @click="dialog = false">取消</el-button
      ><el-button type="primary" :loading="submitting" @click="save">保存草稿</el-button></template
    ></el-dialog
  >
</template>

<style scoped>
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
