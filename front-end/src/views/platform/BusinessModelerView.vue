<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { Plus, Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import MockNotice from '@/components/MockNotice.vue'
import { modelerApi } from '@/api/resources'
import { notifyError } from '@/api/http'

const props = defineProps({ section: { type: String, default: 'roles' } })
const loading = ref(false); const saving = ref(false); const platformRoles = ref([]); const scan = ref(null); const dialog = ref(false); const actionDialog = ref(false); const roleDialog = ref(false); const roleSaving = ref(false)
const snapshotHistory = ref([]); const selectedSnapshotId = ref(null); const scanLoading = ref(false); const scanning = ref(false); const snapshotSaving = ref(false); const defaultSensitivityLevel = ref('NO_MASKING')
const model = reactive({ actions: [], resources: [], entities: [] })
const capabilitySelection = reactive({
  rowScopes: ['OWN_ORGANIZATION', 'ORGANIZATION_AND_DESCENDANTS', 'TENANT', 'USER'],
  columnConditions: ['TRUSTED_NETWORK', 'TIME_RANGE', 'DEVICE_TYPE', 'BROWSER'],
})
const sectionTitle = { roles: '平台角色模板', actions: '动作类型', resources: '资源类型', entities: 'ABAC 实体与敏感字段', capabilities: 'ABAC 控制组件' }
const title = computed(() => sectionTitle[props.section])
const empty = () => ({ actions: [], resources: [], entities: [] })
const draft = reactive({ actionCode: '', name: '', description: '', resourceType: '', ownerService: '', abacProtected: true })
const actionBinding = reactive({ resource: null, actionCodes: [] })
const roleDraft = reactive({ id: null, code: '', name: '', description: '', status: 'ACTIVE', version: null })

async function load() {
  loading.value = true
  try {
    const [catalog, roles] = await Promise.all([modelerApi.catalog(), modelerApi.platformRoles()])
    Object.assign(model, empty(), catalog)
    platformRoles.value = roles
    if (props.section === 'entities') await loadSnapshotHistory()
  } catch (error) {
    notifyError(error)
  } finally {
    loading.value = false
  }
}
async function save() { saving.value = true; try { await modelerApi.saveCatalog(JSON.parse(JSON.stringify(model))); ElMessage.success('平台模型已保存') } catch (error) { notifyError(error) } finally { saving.value = false } }
function openAdd() { Object.assign(draft, { actionCode: '', name: '', description: '', resourceType: '', ownerService: '', abacProtected: true }); dialog.value = true }
function openRoleAdd() { Object.assign(roleDraft, { id: null, code: '', name: '', description: '', status: 'ACTIVE', version: null }); roleDialog.value = true }
function openRoleEdit(role) { Object.assign(roleDraft, { id: role.id, code: role.code, name: role.name, description: role.description || '', status: role.status, version: role.version }); roleDialog.value = true }
async function savePlatformRole() {
  const payload = { name: roleDraft.name.trim(), description: roleDraft.description.trim(), status: roleDraft.status, version: roleDraft.version }
  if ((!roleDraft.id && !roleDraft.code.trim()) || !payload.name) return ElMessage.warning('请填写角色编码和名称')
  roleSaving.value = true
  try {
    if (roleDraft.id) {
      const updated = await modelerApi.updatePlatformRole(roleDraft.id, payload)
      const index = platformRoles.value.findIndex((role) => role.id === updated.id)
      if (index >= 0) platformRoles.value.splice(index, 1, updated)
      ElMessage.success('平台通用角色已更新')
    } else {
      const created = await modelerApi.createPlatformRole({ ...payload, code: roleDraft.code.trim().toUpperCase() })
      platformRoles.value.push(created)
      ElMessage.success('平台通用角色已创建')
    }
    roleDialog.value = false
  } catch (error) {
    notifyError(error)
  } finally {
    roleSaving.value = false
  }
}
async function add() { if (props.section === 'actions') model.actions.push({ actionCode: draft.actionCode.toUpperCase(), name: draft.name, description: draft.description, status: 'ACTIVE' }); if (props.section === 'resources') model.resources.push({ resourceType: draft.resourceType, name: draft.name, ownerService: draft.ownerService, description: draft.description, abacProtected: draft.abacProtected, status: 'ACTIVE', actionCodes: [] }); dialog.value = false; await save() }
function openActionBinding(resource) { actionBinding.resource = resource; actionBinding.actionCodes = [...(resource.actionCodes || [])]; actionDialog.value = true }
async function saveActionBinding() { if (!actionBinding.resource) return; actionBinding.resource.actionCodes = [...actionBinding.actionCodes]; actionDialog.value = false; await save() }
async function remove(list, index, label) { try { await ElMessageBox.confirm(`移除${label}会同步更新平台模型，确认继续？`, '确认移除', { type: 'warning' }); const removed = list[index]; list.splice(index, 1); if (label === '动作') model.resources.forEach((resource) => { resource.actionCodes = (resource.actionCodes || []).filter((code) => code !== removed.actionCode) }); await save() } catch (error) { if (error !== 'cancel') notifyError(error) } }
async function viewSnapshot(snapshotId) {
  if (!snapshotId) return
  scanLoading.value = true
  try { selectedSnapshotId.value = snapshotId; scan.value = await modelerApi.schemaScan(snapshotId) } catch (error) { notifyError(error) } finally { scanLoading.value = false }
}
async function loadSnapshotHistory() {
  scanLoading.value = true
  try {
    snapshotHistory.value = await modelerApi.schemaSnapshots({ limit: 50 })
    const latest = snapshotHistory.value[0]
    if (latest) { defaultSensitivityLevel.value = latest.defaultSensitivityLevel; await viewSnapshot(latest.snapshotId) }
    else { selectedSnapshotId.value = null; scan.value = null }
  } catch (error) {
    notifyError(error)
  } finally {
    scanLoading.value = false
  }
}
async function pullLatest() {
  scanning.value = true
  try {
    scan.value = await modelerApi.startSchemaScan()
    defaultSensitivityLevel.value = scan.value.defaultSensitivityLevel || 'NO_MASKING'
    selectedSnapshotId.value = scan.value.snapshotId
    ElMessage.success('已获取最新表结构')
  } catch (error) {
    notifyError(error)
  } finally {
    scanning.value = false
  }
}
async function saveSnapshot() {
  if (!scan.value || scan.value.saved) return
  snapshotSaving.value = true
  try {
    scan.value = await modelerApi.confirmSchemaScan(scan.value.snapshotId, { defaultSensitivityLevel: defaultSensitivityLevel.value, tables: scan.value.tables.map((table) => ({ tableName: table.tableName, tenantVisible: table.tenantVisible, fields: table.fields.map((field) => ({ fieldName: field.fieldName, sensitivityLevel: field.sensitivityLevel })) })) })
    await loadSnapshotHistory()
    selectedSnapshotId.value = scan.value.snapshotId
    ElMessage.success('快照已保存')
  } catch (error) { notifyError(error) } finally { snapshotSaving.value = false }
}
const snapshotLabel = (item) => `V${item.snapshotVersion} · ${item.tableCount} 表 / ${item.fieldCount} 字段${item.createdAt ? ` · ${String(item.createdAt).replace('T', ' ').slice(0, 19)}` : ''}`
watch(() => props.section, () => { if (props.section === 'entities') loadSnapshotHistory() })
onMounted(load)
</script>

<template>
  <div class="page-heading"><div><h1>{{ title }}</h1><p>平台级配置仅由平台超级管理员维护，租户只能消费开放的资源、动作和 ABAC 元数据。</p></div><div v-if="section === 'entities'" class="heading-actions"><el-button type="primary" :icon="Refresh" :loading="scanning" :disabled="snapshotSaving" @click="pullLatest">拉取最新表结构</el-button><el-button type="success" :loading="snapshotSaving" :disabled="!scan || scan.saved || scanning" @click="saveSnapshot">保存当前快照</el-button></div><el-button v-else-if="section === 'roles'" type="primary" :icon="Plus" @click="openRoleAdd">新增平台角色</el-button><el-button v-else-if="section === 'actions' || section === 'resources'" type="primary" :icon="Plus" @click="openAdd">新增{{ section === 'actions' ? '动作' : '资源' }}</el-button><el-button v-else type="primary" :loading="saving" @click="save">保存配置</el-button></div>
  <MockNotice />
  <section v-loading="loading" class="surface workspace">
    <template v-if="section === 'roles'"><el-alert type="info" :closable="false" title="平台角色模板可由平台超级管理员编辑名称、说明和状态；角色编码创建后保持不变。租户自定义角色在“权限配置器 / 角色配置”维护。"/><el-table :data="platformRoles"><el-table-column prop="code" label="角色编码" min-width="190"/><el-table-column prop="name" label="名称"/><el-table-column prop="description" label="说明" min-width="260"/><el-table-column prop="status" label="状态" width="110"/><el-table-column label="操作" width="90"><template #default="{ row }"><el-button link type="primary" @click="openRoleEdit(row)">编辑</el-button></template></el-table-column></el-table></template>
    <template v-else-if="section === 'actions'"><el-table :data="model.actions"><el-table-column prop="actionCode" label="动作编码"/><el-table-column prop="name" label="名称"/><el-table-column prop="description" label="说明"/><el-table-column label="状态" width="120"><template #default="{ row }"><el-switch v-model="row.status" active-value="ACTIVE" inactive-value="DISABLED" @change="save"/></template></el-table-column><el-table-column label="操作" width="80"><template #default="{ $index }"><el-button link type="danger" @click="remove(model.actions, $index, '动作')">移除</el-button></template></el-table-column></el-table></template>
    <template v-else-if="section === 'resources'"><el-table :data="model.resources"><el-table-column prop="resourceType" label="资源编码"/><el-table-column prop="name" label="名称"/><el-table-column prop="ownerService" label="所属服务" min-width="190"/><el-table-column label="可用动作" min-width="210"><template #default="{ row }"><el-tag v-for="code in row.actionCodes || []" :key="code" size="small" class="action-tag">{{ code }}</el-tag><span v-if="!(row.actionCodes || []).length" class="muted">未关联</span></template></el-table-column><el-table-column label="ABAC" width="105"><template #default="{ row }"><el-switch v-model="row.abacProtected" @change="save"/></template></el-table-column><el-table-column label="状态" width="120"><template #default="{ row }"><el-switch v-model="row.status" active-value="ACTIVE" inactive-value="DISABLED" @change="save"/></template></el-table-column><el-table-column label="操作" width="155"><template #default="{ row, $index }"><el-button link type="primary" @click="openActionBinding(row)">关联动作</el-button><el-button link type="danger" @click="remove(model.resources, $index, '资源')">移除</el-button></template></el-table-column></el-table></template>
    <template v-else-if="section === 'entities'">
      <el-alert type="warning" :closable="false" title="扫描只读取表名和字段名，不读取业务数据。拉取结果仅在浏览器中暂存；请配置敏感级别后点击“保存当前快照”。"/>
      <div v-loading="scanLoading || scanning || snapshotSaving" :element-loading-text="scanning ? '正在拉取数据库表结构，请稍候…' : snapshotSaving ? '正在保存字段快照…' : '正在加载历史快照…'" class="scan-panel">
        <div class="scan-toolbar">
          <el-select v-model="selectedSnapshotId" :disabled="scanning || scanLoading || snapshotSaving || !snapshotHistory.length" placeholder="选择已保存的历史快照" @change="viewSnapshot"><el-option v-for="item in snapshotHistory" :key="item.snapshotId" :label="snapshotLabel(item)" :value="item.snapshotId"/></el-select>
          <el-select v-model="defaultSensitivityLevel" :disabled="scan?.saved || scanning || snapshotSaving"><el-option label="平台默认：无需遮蔽" value="NO_MASKING"/><el-option label="平台默认：部分遮蔽" value="PARTIAL_MASKING"/><el-option label="平台默认：全部遮蔽" value="FULL_MASKING"/></el-select>
        </div>
        <section class="scan-result">
          <el-empty v-if="!scan" description="暂无已保存快照，请点击“拉取最新表结构”获取当前表结构"/>
          <template v-else>
            <div class="scan-summary"><b>{{ scan.saved ? '历史快照' : '待保存扫描' }}{{ scan.snapshotVersion ? ` V${scan.snapshotVersion}` : '' }}</b><el-tag :type="scan.saved ? 'success' : 'warning'">{{ scan.saved ? '已保存' : '待确认' }}</el-tag><span>{{ scan.tables?.length || 0 }} 张表 · 默认 {{ defaultSensitivityLevel }}</span></div>
            <el-collapse v-if="scan.tables?.length"><el-collapse-item v-for="table in scan.tables" :key="table.tableName"><template #title><div class="scan-table-title"><span>{{ table.tableName }} · {{ table.fields?.length || 0 }} 个字段</span><el-switch v-model="table.tenantVisible" :disabled="scan.saved || snapshotSaving" active-text="租户可见" inactive-text="租户不可见" @click.stop/></div></template><el-table :data="table.fields" size="small"><el-table-column prop="fieldName" label="字段名"/><el-table-column label="敏感级别" width="190"><template #default="{ row }"><el-select v-model="row.sensitivityLevel" :disabled="scan.saved || snapshotSaving" size="small"><el-option label="无需遮蔽" value="NO_MASKING"/><el-option label="部分遮蔽（遮盖中间 70%）" value="PARTIAL_MASKING"/><el-option label="全部遮蔽" value="FULL_MASKING"/></el-select></template></el-table-column></el-table></el-collapse-item></el-collapse>
          </template>
        </section>
      </div>
      <el-divider content-position="left">当前已保存的 ABAC 实体与敏感字段配置</el-divider>
      <el-collapse><el-collapse-item v-for="entity in model.entities" :key="entity.id || entity.resourceType" :title="`${entity.resourceType} · ${entity.schemaName}.${entity.tableName}`"><template #title><b>{{ entity.resourceType }}</b><span class="muted">{{ entity.schemaName }}.{{ entity.tableName }}</span></template><div class="entity-meta">主键 {{ entity.primaryKeyField }} · 租户字段 {{ entity.tenantField }} · 用户候选字段 {{ entity.userFields?.join('、') || '无' }} <el-switch v-model="entity.tenantVisible" active-text="租户可见" @change="save"/></div><el-table :data="entity.fields"><el-table-column prop="fieldName" label="字段"/><el-table-column prop="columnComment" label="注释"/><el-table-column label="平台敏感字段" width="135"><template #default="{ row }"><el-switch v-model="row.sensitive" @change="save"/></template></el-table-column><el-table-column label="敏感遮蔽等级" width="220"><template #default="{ row }"><el-select v-model="row.defaultMaskStrategy" @change="save"><el-option label="无需遮蔽" value="NONE"/><el-option label="部分遮蔽（遮盖中间 70%）" value="PARTIAL_MASK"/><el-option label="全部遮蔽" value="FULL_MASK"/></el-select></template></el-table-column></el-table></el-collapse-item></el-collapse>
    </template>
    <template v-else><el-alert type="info" :closable="false" title="平台只决定这些组件是否向租户开放；租户在 ABAC 权限包中为每张开放实体组合行规则与列规则。表结构拉取已移至“ABAC 实体字段”页面。"/><div class="capability-grid"><section><h3>行级组件</h3><el-checkbox-group v-model="capabilitySelection.rowScopes"><el-checkbox label="OWN_ORGANIZATION">所在组织</el-checkbox><el-checkbox label="ORGANIZATION_AND_DESCENDANTS">所在组织及下级</el-checkbox><el-checkbox label="TENANT">全租户</el-checkbox><el-checkbox label="USER">用户级</el-checkbox></el-checkbox-group></section><section><h3>列级条件</h3><el-checkbox-group v-model="capabilitySelection.columnConditions"><el-checkbox label="TRUSTED_NETWORK">可信内网</el-checkbox><el-checkbox label="TIME_RANGE">时间段</el-checkbox><el-checkbox label="DEVICE_TYPE">设备类型</el-checkbox><el-checkbox label="BROWSER">浏览器</el-checkbox></el-checkbox-group></section></div></template>
  </section>
  <el-dialog v-model="roleDialog" :title="roleDraft.id ? '编辑平台通用角色' : '新增平台通用角色'" width="480"><el-form label-position="top" @submit.prevent="savePlatformRole"><el-form-item label="角色编码" required><el-input v-model="roleDraft.code" maxlength="64" :disabled="Boolean(roleDraft.id)" placeholder="例如 SALES_MANAGER_TEMPLATE"/></el-form-item><el-form-item label="角色名称" required><el-input v-model="roleDraft.name" maxlength="128" placeholder="例如 销售经理模板"/></el-form-item><el-form-item label="状态"><el-select v-model="roleDraft.status"><el-option label="启用" value="ACTIVE"/><el-option label="停用" value="DISABLED"/></el-select></el-form-item><el-form-item label="说明"><el-input v-model="roleDraft.description" type="textarea" maxlength="512" show-word-limit placeholder="平台通用角色模板"/></el-form-item></el-form><template #footer><el-button @click="roleDialog = false">取消</el-button><el-button type="primary" :loading="roleSaving" @click="savePlatformRole">{{ roleDraft.id ? '保存' : '创建' }}</el-button></template></el-dialog>
  <el-dialog v-model="actionDialog" :title="`关联动作 · ${actionBinding.resource?.name || ''}`" width="520"><el-alert type="info" :closable="false" title="仅可选择“动作类型”页面已配置的动作；保存后角色权限配置只能为该资源勾选这些动作。"/><el-checkbox-group v-model="actionBinding.actionCodes" class="action-check-list"><el-checkbox v-for="action in model.actions" :key="action.actionCode" :label="action.actionCode" :disabled="action.status !== 'ACTIVE'">{{ action.name }}（{{ action.actionCode }}）</el-checkbox></el-checkbox-group><template #footer><el-button @click="actionDialog = false">取消</el-button><el-button type="primary" :loading="saving" @click="saveActionBinding">保存关联</el-button></template></el-dialog>
  <el-dialog v-model="dialog" :title="section === 'actions' ? '新增动作类型' : '新增资源类型'" width="480"><el-form label-position="top"><template v-if="section === 'actions'"><el-form-item label="动作编码"><el-input v-model="draft.actionCode" placeholder="例如 PUBLISH"/></el-form-item></template><template v-else><el-form-item label="资源编码"><el-input v-model="draft.resourceType" placeholder="例如 vehicle"/></el-form-item><el-form-item label="所属服务"><el-input v-model="draft.ownerService" placeholder="cargo-vehicle-service"/></el-form-item><el-form-item label="启用 ABAC"><el-switch v-model="draft.abacProtected"/></el-form-item></template><el-form-item label="名称"><el-input v-model="draft.name"/></el-form-item><el-form-item label="说明"><el-input v-model="draft.description" type="textarea"/></el-form-item></el-form><template #footer><el-button @click="dialog = false">取消</el-button><el-button type="primary" @click="add">保存</el-button></template></el-dialog>
</template>

<style scoped>.workspace{padding:18px}.workspace :deep(.el-alert){margin-bottom:16px}.heading-actions{display:flex;gap:10px}.muted{margin-left:14px;color:var(--el-text-color-secondary);font-size:12px}.action-tag{margin:2px}.action-check-list{display:grid;gap:12px;margin-top:18px}.entity-meta{display:flex;align-items:center;gap:12px;padding:0 0 12px;color:var(--el-text-color-secondary);font-size:12px}.entity-meta .el-switch{margin-left:auto}.scan-toolbar{display:grid;grid-template-columns:minmax(320px,1fr) auto;gap:12px;margin-bottom:16px}.scan-result{min-height:150px;padding:14px;border:1px solid var(--el-border-color);border-radius:8px;background:var(--el-fill-color-extra-light)}.scan-summary{display:flex;align-items:center;gap:12px;margin-bottom:12px}.scan-summary span{color:var(--el-text-color-secondary);font-size:12px}.scan-table-title{display:flex;align-items:center;width:calc(100% - 32px);gap:12px}.scan-table-title .el-switch{margin-left:auto}.capability-grid{display:grid;grid-template-columns:repeat(2,1fr);gap:16px}.capability-grid section{padding:18px;border:1px solid var(--el-border-color);border-radius:8px}.capability-grid h3{margin-top:0}.capability-grid .el-checkbox-group{display:grid;gap:12px}.capability-grid .el-select{width:100%}@media(max-width:800px){.scan-toolbar,.capability-grid{grid-template-columns:1fr}}</style>
