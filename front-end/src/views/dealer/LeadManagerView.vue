<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import MockNotice from '@/components/MockNotice.vue'
import { leadApi, organizationApi, permissionApi } from '@/api/resources'
import { dateTime } from '@/utils/format'
import { notifyError } from '@/api/http'
import { useOrganizationStore } from '@/stores/organization'
const organization = useOrganizationStore()
const loading = ref(false)
const data = ref({ items: [], total: 0 })
const tenantUsers = ref([])
const drawer = ref(false)
const assignDialog = ref(false)
const current = ref(null)
const assignees = ref([])
const filters = reactive({ page: 1, pageSize: 20, status: '' })
const follow = reactive({ status: 'CONTACTED', content: '' })
const assignment = reactive({ assigneeUserId: null, version: 0 })
async function load() {
  if (!organization.selectedId) {
    data.value = { items: [], total: 0 }
    return
  }
  loading.value = true
  try {
    const [leads, users] = await Promise.all([
      leadApi.list({ ...filters, organizationId: organization.selectedId }),
      organizationApi.tenantUsers(),
    ])
    data.value = leads
    tenantUsers.value = Array.isArray(users) ? users : users?.items || []
  } finally {
    loading.value = false
  }
}
async function submit() {
  try {
    await leadApi.follow(current.value.id, { ...follow, version: current.value.version })
    drawer.value = false
    await load()
    ElMessage.success('跟进记录已保存')
  } catch (e) {
    notifyError(e)
  }
}
onMounted(load)
function assigneeLabel(user) {
  const name = user.fullName || user.username
  const roles =
    user.roles
      ?.map((item) => item.roleName)
      .filter(Boolean)
      .join('、') || '已配置线索跟进权限'
  return `${name}（${user.username}） · ${user.organizationName} · ${roles}`
}
function assigneeName(row) {
  const user = tenantUsers.value.find((item) => Number(item.id) === Number(row.assigneeUserId))
  if (!user) return `用户 ID ${row.assigneeUserId}`
  return `${user.fullName || user.username}（${user.username} · ID ${user.id}）`
}
const assignState = ref('idle')
async function openAssign(row) {
  try {
    current.value = row
    assignment.assigneeUserId = null
    assignment.version = row.version
    assignState.value = 'loading'
    const organizationId = Number(row.organizationId)
    if (!Number.isInteger(organizationId) || organizationId <= 0)
      throw new Error('线索未返回所属车源门店，无法加载分配人员')
    const candidates = await organizationApi.leadAssigneeCandidates(organizationId)
    const userIds = [...new Set(candidates.map((item) => Number(item.userId)))]
    const permissions = userIds.length
      ? await permissionApi.leadAssigneePermissions(organizationId, userIds)
      : []
    const permissionsByUser = new Map(
      permissions
        .filter((item) => item.canFollow === true || item.allowed === true)
        .map((item) => [Number(item.userId), item]),
    )
    assignees.value = candidates
      .filter((item) => permissionsByUser.has(Number(item.userId)))
      .map((item) => ({
        ...item,
        id: item.userId,
        roles: permissionsByUser.get(Number(item.userId)).roles || [],
      }))
    assignState.value = assignees.value.length
      ? 'ready'
      : candidates.length
        ? 'no-permission'
        : 'no-members'
    assignDialog.value = true
  } catch (e) {
    assignState.value = 'error'
    notifyError(e)
  }
}
async function saveAssignment() {
  if (!assignment.assigneeUserId) return ElMessage.warning('请选择门店销售人员')
  try {
    await leadApi.assign(current.value.id, {
      ...assignment,
      assigneeUserId: Number(assignment.assigneeUserId),
    })
    assignDialog.value = false
    await load()
    ElMessage.success('线索已分配')
  } catch (e) {
    notifyError(e)
  }
}
const tag = {
  NEW: 'warning',
  CONTACTED: 'primary',
  APPOINTED: 'primary',
  VISITED: 'success',
  WON: 'success',
  LOST: 'info',
}
</script>
<template>
  <div class="page-heading">
    <div>
      <h1>线索管理</h1>
      <p>门店管理员可分配线索；销售仅可查看和跟进分配给自己的线索。</p>
    </div>
  </div>
  <MockNotice />
  <section class="surface">
    <div class="toolbar">
      <el-select v-model="filters.status" clearable placeholder="全部状态" @change="load"
        ><el-option label="新线索" value="NEW" /><el-option
          label="已联系"
          value="CONTACTED" /><el-option label="已预约" value="APPOINTED" /><el-option
          label="已到店"
          value="VISITED" /><el-option label="成交" value="WON" /><el-option
          label="流失"
          value="LOST" /></el-select
      ><span class="muted">共 {{ data.total }} 条</span>
    </div>
    <el-table v-loading="loading" :data="data.items"
      ><el-table-column prop="id" label="线索编号" width="150" /><el-table-column
        label="客户"
        min-width="160"
        ><template #default="{ row }"
          ><b>{{ row.contactName }}</b>
          <div class="muted">{{ row.mobile }}</div></template
        ></el-table-column
      ><el-table-column prop="leadType" label="需求" /><el-table-column label="跟进人" min-width="190"><template #default="{ row }"><span v-if="row.assigneeUserId">{{ assigneeName(row) }}</span><span v-else class="muted">未分配</span></template></el-table-column><el-table-column label="状态" width="110"
        ><template #default="{ row }"
          ><el-tag :type="tag[row.status]" effect="plain">{{ row.status }}</el-tag></template
        ></el-table-column
      ><el-table-column label="预约时间" width="170"
        ><template #default="{ row }">{{ dateTime(row.appointmentAt) }}</template></el-table-column
      ><el-table-column label="操作" width="130"
        ><template #default="{ row }"
          ><el-button
            link
            type="primary"
            @click="current = row; drawer = true"
            >跟进</el-button
          ><el-button v-if="row.canAssign && !row.assigneeUserId" link @click="openAssign(row)"
            >分配</el-button
          ></template
        ></el-table-column
      ></el-table
    >
  </section>
  <el-drawer v-model="drawer" title="线索跟进" size="440" @closed="current = null"
    ><template v-if="current"
      ><el-descriptions :column="1" border
        ><el-descriptions-item label="客户">{{ current.contactName }}</el-descriptions-item
        ><el-descriptions-item label="电话">{{ current.mobile }}</el-descriptions-item
        ><el-descriptions-item label="需求">{{
          current.leadType
        }}</el-descriptions-item></el-descriptions
      ><el-form label-position="top" class="follow-form"
        ><el-form-item label="跟进状态"
          ><el-select v-model="follow.status"
            ><el-option label="已联系" value="CONTACTED" /><el-option
              label="已预约"
              value="APPOINTED" /><el-option label="已到店" value="VISITED" /><el-option
              label="成交"
              value="WON" /><el-option label="流失" value="LOST" /></el-select></el-form-item
        ><el-form-item label="跟进备注"
          ><el-input
            v-model="follow.content"
            type="textarea"
            :rows="5"
            maxlength="500" /></el-form-item></el-form
      ><el-button type="primary" @click="submit">保存跟进</el-button></template
    ></el-drawer
  ><el-dialog v-model="assignDialog" title="分配线索" width="560"
    ><el-form label-position="top"
      ><el-form-item label="门店销售"
        ><el-select
          v-model="assignment.assigneeUserId"
          filterable
          placeholder="选择当前组织或子组织的销售人员"
          style="width: 100%"
          ><el-option
            v-for="user in assignees"
            :key="user.id"
            :value="user.id"
            :label="assigneeLabel(user)" /></el-select
      ></el-form-item>
      <p class="muted">
        仅展示当前组织或子组织的启用成员，且必须拥有“销售线索-跟进”权限。分配后不能再次更换负责人。
      </p></el-form
    ><template #footer
      ><el-button @click="assignDialog = false">取消</el-button
      ><el-button type="primary" @click="saveAssignment">确认分配</el-button></template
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
.follow-form {
  margin-top: 20px;
}
.muted {
  font-size: 12px;
}
</style>
