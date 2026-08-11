<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { OfficeBuilding, Search, User } from '@element-plus/icons-vue'
import MockNotice from '@/components/MockNotice.vue'
import { organizationApi } from '@/api/resources'
import { notifyError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const formRef = ref()
const auth = useAuthStore()
const creating = ref(false)
const result = ref(null)
const activeTab = ref('tenant')
const tenants = ref([])
const creatingUser = ref(false)
const userResult = ref(null)
const adminSearchDialog = ref(false)
const adminKeyword = ref('')
const adminCandidates = ref([])
const selectedAdmin = ref(null)
const form = reactive({
  tenantCode: '',
  tenantName: '',
  adminUserId: '',
})
const userForm = reactive({ tenantId: '', username: '', fullName: '', password: '', confirmPassword: '' })

const rules = {
  tenantCode: [
    { required: true, message: '请输入租户编码', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_-]{2,64}$/, message: '使用 2–64 位字母、数字、下划线或连字符', trigger: 'blur' },
  ],
  tenantName: [{ required: true, message: '请输入租户名称', trigger: 'blur' }, { max: 128, message: '最多 128 个字符', trigger: 'blur' }],
  adminUserId: [{ required: true, message: '请输入已有用户 ID', trigger: 'blur' }, { pattern: /^[1-9]\d*$/, message: '请输入有效的用户 ID', trigger: 'blur' }],
}

async function provision() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  try {
    await ElMessageBox.confirm(
      `将创建“${form.tenantName}”及其根组织，并将指定已有用户设为首个租户管理员。此操作会立即生效，确认继续？`,
      '确认开通租户',
      { type: 'warning', confirmButtonText: '开通租户', cancelButtonText: '取消' },
    )
    creating.value = true
    result.value = await organizationApi.provisionTenant({
      tenantCode: form.tenantCode.trim(),
      tenantName: form.tenantName.trim(),
      adminUserId: Number(form.adminUserId),
    })
    // 新租户已将当前平台管理员加入租户成员关系；刷新会话即可立刻更新左上角可选租户。
    await auth.refresh()
    await loadTenants()
    ElMessage.success('租户已开通')
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') notifyError(error)
  } finally {
    creating.value = false
  }
}

function createAnother() {
  result.value = null
  formRef.value.resetFields()
}

async function loadTenants() { try { tenants.value = await organizationApi.tenants() } catch (error) { notifyError(error) } }
async function searchAdmins() {
  if (!adminKeyword.value.trim()) return
  try { adminCandidates.value = await organizationApi.searchPlatformUsers(adminKeyword.value.trim()) } catch (error) { notifyError(error) }
}
function selectAdmin(user) {
  form.adminUserId = String(user.id)
  selectedAdmin.value = user
  adminSearchDialog.value = false
  adminKeyword.value = ''
  adminCandidates.value = []
}
async function createUser() {
  if (!userForm.username || !userForm.fullName || userForm.password.length < 8) return ElMessage.warning('请完整填写普通用户信息')
  if (userForm.password !== userForm.confirmPassword) return ElMessage.warning('两次密码输入不一致')
  // 新一次提交开始后，不能保留上一次成功创建的结果，以免失败时误导为本次创建成功。
  userResult.value = null
  creatingUser.value = true
  try {
    const request = {
      tenantId: userForm.tenantId ? Number(userForm.tenantId) : null,
      username: userForm.username.trim(),
      fullName: userForm.fullName.trim(),
      password: userForm.password,
    }
    const created = await organizationApi.createTenantUser(request)
    // 创建接口必须回传本次账号和姓名。拒绝旧服务“复用既有账号”的模糊成功响应，
    // 避免页面把未写入姓名或未实际创建的账号显示为创建成功。
    if (created?.username !== request.username || created?.fullName !== request.fullName) {
      throw new Error('用户创建结果未能确认，请刷新成员列表后重试。')
    }
    userResult.value = created
    userForm.username = ''; userForm.fullName = ''; userForm.password = ''; userForm.confirmPassword = ''
    ElMessage.success(created.tenantId ? '普通用户已创建并加入租户根组织' : '普通用户已创建，暂未分配租户')
  } catch (error) { notifyError(error) } finally { creatingUser.value = false }
}
onMounted(loadTenants)
</script>

<template>
  <div class="page-heading">
    <div>
      <h1>租户与用户</h1>
      <p>仅平台超级管理员可用。创建租户并为新账号或已有平台账号建立租户成员关系。</p>
    </div>
  </div>

  <MockNotice domain="organization" />

  <el-tabs v-model="activeTab" class="tenant-user-tabs">
    <el-tab-pane label="创建租户" name="tenant" />
    <el-tab-pane label="创建用户" name="user" />
  </el-tabs>

  <section v-show="activeTab === 'tenant'" v-if="!result" class="provision-layout">
    <div class="surface form-card">
      <header><el-icon><OfficeBuilding /></el-icon><div><h2>租户信息</h2><p>租户编码创建后不可复用，请使用稳定的业务标识。</p></div></header>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="provision">
        <el-form-item label="租户编码" prop="tenantCode"><el-input v-model="form.tenantCode" placeholder="例如 huanan-auto" autocomplete="off" /></el-form-item>
        <el-form-item label="租户名称" prop="tenantName"><el-input v-model="form.tenantName" placeholder="例如 华南汽车集团" /></el-form-item>
        <el-divider />
        <header><el-icon><User /></el-icon><div><h2>首个租户管理员</h2><p>引用一个已有用户。系统将其加入新租户根组织，并绑定平台级租户超级管理员角色。</p></div></header>
        <el-form-item label="首个管理员" prop="adminUserId"><el-input v-model="form.adminUserId" readonly placeholder="通过搜索选择已有用户"><template #append><el-button :icon="Search" @click="adminSearchDialog = true">搜索用户</el-button></template></el-input><p v-if="selectedAdmin" class="selected-admin">已选择：{{ selectedAdmin.fullName || selectedAdmin.username }}（账号：{{ selectedAdmin.username }}，ID：{{ selectedAdmin.id }}）</p></el-form-item>
        <el-button type="primary" native-type="submit" :loading="creating">开通租户</el-button>
      </el-form>
    </div>

    <aside class="surface checklist">
      <p class="eyebrow">将自动完成</p>
      <ol>
        <li><span>1</span><div><b>创建租户</b><small>状态从 PROVISIONING 变为 ACTIVE</small></div></li>
        <li><span>2</span><div><b>创建根组织</b><small>以租户名称创建 CLUSTER 集团节点</small></div></li>
        <li><span>3</span><div><b>引用已有管理员账号</b><small>将账号加入新租户</small></div></li>
        <li><span>4</span><div><b>绑定平台级租户管理员角色</b><small>账号成为根组织的启用成员</small></div></li>
      </ol>
      <el-alert type="warning" :closable="false" show-icon title="管理员必须是已创建且处于启用状态的用户。" />
    </aside>
  </section>
  <section v-show="activeTab === 'user'" class="surface user-card">
    <header><el-icon><User /></el-icon><div><h2>普通用户账号</h2><p>创建新的普通用户账号；登录账号必须唯一，不能覆盖已有账号。</p></div></header>
    <el-form label-position="top" @submit.prevent="createUser"><div class="two-columns"><el-form-item label="所属租户"><el-select v-model="userForm.tenantId" placeholder="请选择所属租户"><el-option label="暂不分配租户" value=""/><el-option v-for="tenant in tenants.filter((item) => item.tenantType === 'NORMAL')" :key="tenant.id" :label="tenant.name" :value="tenant.id"/></el-select></el-form-item><el-form-item label="用户账号" required><el-input v-model="userForm.username" autocomplete="username"/></el-form-item></div><div class="two-columns"><el-form-item label="用户姓名" required><el-input v-model="userForm.fullName" autocomplete="name"/></el-form-item><el-form-item label="初始密码" required><el-input v-model="userForm.password" type="password" show-password autocomplete="new-password"/></el-form-item></div><div class="two-columns"><el-form-item label="确认初始密码" required><el-input v-model="userForm.confirmPassword" type="password" show-password autocomplete="new-password"/></el-form-item></div><el-button type="primary" native-type="submit" :loading="creatingUser">创建普通用户</el-button></el-form>
    <el-alert v-if="userResult" class="post-create" type="success" :closable="false" :title="userResult.tenantId ? `${userResult.fullName}（${userResult.username}）已加入租户 ${userResult.tenantId}` : `${userResult.fullName}（${userResult.username}）已创建，暂未分配租户`"/>
  </section>

  <section v-show="activeTab === 'tenant'" v-if="result" class="surface success-card">
    <el-result icon="success" title="租户已开通" :sub-title="`${result.tenantName}（${result.tenantCode}）已处于 ${result.status} 状态`">
      <template #extra>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="租户 ID">{{ result.tenantId }}</el-descriptions-item>
          <el-descriptions-item label="根组织 ID">{{ result.rootOrganizationId }}</el-descriptions-item>
          <el-descriptions-item label="管理员用户 ID">{{ result.adminUserId }}</el-descriptions-item>
          <el-descriptions-item label="管理员角色 ID" :span="2">{{ result.tenantAdminRoleId }}</el-descriptions-item>
        </el-descriptions>
        <el-alert class="post-create" type="info" :closable="false" title="管理员已被加入根组织并绑定平台级租户管理员角色。" />
        <el-button @click="createAnother">继续开通租户</el-button>
      </template>
    </el-result>
  </section>
  <el-dialog v-model="adminSearchDialog" title="选择首个管理员" width="620" @closed="adminCandidates = []; adminKeyword = ''">
    <el-input v-model="adminKeyword" placeholder="输入用户 ID、登录账号或姓名后搜索" @keyup.enter="searchAdmins"><template #append><el-button :icon="Search" @click="searchAdmins">搜索</el-button></template></el-input>
    <el-table v-if="adminCandidates.length" :data="adminCandidates" class="admin-candidates"><el-table-column label="姓名"><template #default="{ row }">{{ row.fullName || '未填写' }}</template></el-table-column><el-table-column prop="username" label="登录账号"/><el-table-column prop="id" label="用户 ID" width="110"/><el-table-column label="操作" width="90"><template #default="{ row }"><el-button link type="primary" @click="selectAdmin(row)">选择</el-button></template></el-table-column></el-table>
    <el-empty v-else description="请输入关键词搜索；默认不展示用户" :image-size="70"/>
  </el-dialog>
</template>

<style scoped>
.tenant-user-tabs{margin-bottom:18px}.tenant-user-tabs :deep(.el-tabs__header){margin:0;border-bottom:1px solid var(--el-border-color-lighter)}.tenant-user-tabs :deep(.el-tabs__content){display:none}.provision-layout { display: grid; grid-template-columns: minmax(0, 1fr) 330px; gap: 16px; align-items: start; }
.form-card { padding: 28px; }.form-card header { display: flex; gap: 11px; align-items: flex-start; margin-bottom: 20px; }.form-card header>.el-icon { margin-top: 2px; color: var(--el-color-primary); font-size: 19px; }.form-card h2 { margin: 0 0 4px; font-size: 17px; }.form-card header p { margin: 0; color: var(--el-text-color-secondary); font-size: 13px; }.form-card .el-divider { margin: 26px 0; }.form-card .el-button { min-width: 120px; }.two-columns { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
.checklist { padding: 24px; }.eyebrow { margin: 0 0 18px; color: var(--el-color-primary); font-size: 11px; font-weight: 750; letter-spacing: .12em; }.checklist ol { display: grid; gap: 17px; margin: 0 0 24px; padding: 0; list-style: none; }.checklist li { display: flex; gap: 11px; }.checklist li>span { display: grid; flex: 0 0 22px; width: 22px; height: 22px; place-items: center; border-radius: 50%; background: var(--el-fill-color-light); color: var(--el-color-primary); font-size: 12px; font-weight: 700; }.checklist li>div { display: grid; gap: 3px; }.checklist small { color: var(--el-text-color-secondary); font-size: 12px; line-height: 1.45; }
.success-card { max-width: 760px; margin: 0 auto; padding: 22px; }.success-card :deep(.el-result__extra) { width: min(100%, 560px); margin-inline: auto; }.post-create { margin: 16px 0; }.selected-admin{margin:7px 0 0;color:var(--el-text-color-secondary);font-size:12px}.admin-candidates{margin-top:16px}.user-card { margin-top:16px;padding:28px }.user-card header { display:flex;gap:11px;align-items:flex-start;margin-bottom:20px }.user-card h2{margin:0 0 4px;font-size:17px}.user-card header p{margin:0;color:var(--el-text-color-secondary);font-size:13px}
@media (max-width: 850px) { .provision-layout { grid-template-columns: 1fr; }.two-columns { grid-template-columns: 1fr; gap: 0; } }
</style>
