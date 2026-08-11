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
const defaultCapabilities = () => ({
  rowOptions: ['PARENT_ALL', 'PARENT_USER', 'SELF_ALL', 'SELF_USER', 'CHILD_ALL', 'CHILD_USER'],
  columnConditions: ['TRUSTED_NETWORK', 'TIME_RANGE', 'DEVICE_TYPE', 'BROWSER'],
})
const model = reactive({
  actions: [],
  resources: [],
  entities: [],
  entityRelations: [],
  abacCapabilities: defaultCapabilities(),
})
const sectionTitle = { roles: '平台角色模板', actions: '动作类型', resources: '资源类型', entities: 'ABAC 实体与敏感字段', relations: 'ABAC 父子实体关系', capabilities: 'ABAC 控制组件' }
const title = computed(() => sectionTitle[props.section])
const empty = () => ({ actions: [], resources: [], entities: [], entityRelations: [], abacCapabilities: defaultCapabilities() })
const draft = reactive({ actionCode: '', name: '', description: '', resourceType: '', ownerService: '', abacProtected: true })
const actionBinding = reactive({ resource: null, actionCodes: [] })
const roleDraft = reactive({ id: null, code: '', name: '', description: '', status: 'ACTIVE', version: null })
const maskToneClass = (strategy) => {
  if (strategy === 'FULL_MASKING') return 'mask-select--full'
  if (strategy === 'PARTIAL_MASKING') return 'mask-select--partial'
  return 'mask-select--none'
}

async function load() {
  loading.value = true
  try {
    const [catalog, roles] = await Promise.all([modelerApi.catalog(), modelerApi.platformRoles()])
    Object.assign(model, empty(), catalog)
    model.abacCapabilities = {
      rowOptions: catalog.abacCapabilities?.rowOptions || defaultCapabilities().rowOptions,
      columnConditions:
        catalog.abacCapabilities?.columnConditions || defaultCapabilities().columnConditions,
    }
    platformRoles.value = roles
    if (props.section === 'entities' || props.section === 'relations') await loadSnapshotHistory()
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
    scan.value = await modelerApi.confirmSchemaScan(scan.value.snapshotId, { defaultSensitivityLevel: defaultSensitivityLevel.value, tables: scan.value.tables.map((table) => ({ tableName: table.tableName, rowRuleVisible: table.rowRuleVisible, columnRuleVisible: table.columnRuleVisible, fields: table.fields.map((field) => ({ fieldName: field.fieldName, sensitivityLevel: field.sensitivityLevel })) })) })
    await loadSnapshotHistory()
    selectedSnapshotId.value = scan.value.snapshotId
    ElMessage.success('快照已保存')
  } catch (error) { notifyError(error) } finally { snapshotSaving.value = false }
}
const snapshotLabel = (item) => `V${item.snapshotVersion} · ${item.tableCount} 表 / ${item.fieldCount} 字段${item.createdAt ? ` · ${String(item.createdAt).replace('T', ' ').slice(0, 19)}` : ''}`
const tableOptions = computed(() => scan.value?.tables || [])
const tableFields = (tableName) => tableOptions.value.find((table) => table.tableName === tableName)?.fields || []
function addRelation() { model.entityRelations.push({ id: null, parentTable: '', parentField: '', childTable: '', childField: '', status: 'ACTIVE' }) }
function selectRelationTable(relation, side) { relation[`${side}Field`] = '' }
watch(() => props.section, () => { if (props.section === 'entities' || props.section === 'relations') loadSnapshotHistory() })
onMounted(load)
</script>

<template>
  <div class="page-heading"><div><h1>{{ title }}</h1><p>平台级配置仅由平台超级管理员维护，租户只能消费开放的资源、动作和 ABAC 元数据。</p></div><div v-if="section === 'entities'" class="heading-actions"><el-button type="primary" :icon="Refresh" :loading="scanning" :disabled="snapshotSaving" @click="pullLatest">拉取最新表结构</el-button><el-button type="success" :loading="snapshotSaving" :disabled="!scan || scan.saved || scanning" @click="saveSnapshot">保存当前快照</el-button></div><div v-else-if="section === 'relations'" class="heading-actions"><el-button :icon="Plus" @click="addRelation">新增关系</el-button><el-button type="primary" :loading="saving" @click="save">保存配置</el-button></div><el-button v-else-if="section === 'roles'" type="primary" :icon="Plus" @click="openRoleAdd">新增平台角色</el-button><el-button v-else-if="section === 'actions' || section === 'resources'" type="primary" :icon="Plus" @click="openAdd">新增{{ section === 'actions' ? '动作' : '资源' }}</el-button><el-button v-else type="primary" :loading="saving" @click="save">保存配置</el-button></div>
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
            <div v-if="scan.tables?.length" class="scan-table-header"><span>表名</span><span>行级配置可见</span><span>列级配置可见</span></div>
            <el-collapse v-if="scan.tables?.length"><el-collapse-item v-for="table in scan.tables" :key="table.tableName"><template #title><div class="scan-table-title"><span>{{ table.tableName }} · {{ table.fields?.length || 0 }} 个字段</span><el-switch v-model="table.rowRuleVisible" :disabled="scan.saved || snapshotSaving" @click.stop/><el-switch v-model="table.columnRuleVisible" :disabled="scan.saved || snapshotSaving" @click.stop/></div></template><el-table :data="table.fields" size="small"><el-table-column prop="fieldName" label="字段名"/><el-table-column label="敏感级别" width="190"><template #default="{ row }"><el-select v-model="row.sensitivityLevel" :class="maskToneClass(row.sensitivityLevel)" :disabled="scan.saved || snapshotSaving" size="small"><el-option label="无需遮蔽" value="NO_MASKING" class="mask-option--none"/><el-option label="部分遮蔽（遮盖中间 70%）" value="PARTIAL_MASKING" class="mask-option--partial"/><el-option label="全部遮蔽" value="FULL_MASKING" class="mask-option--full"/></el-select></template></el-table-column></el-table></el-collapse-item></el-collapse>
          </template>
        </section>
      </div>
    </template>
    <template v-else-if="section === 'relations'"><el-alert type="info" :closable="false" title="子表行级权限继承父表；每个子表只能配置一个直接父表，父子表不能相同。"/><el-empty v-if="!tableOptions.length" description="请先在 ABAC 实体字段页面保存数据库结构快照"/><el-table v-else :data="model.entityRelations"><el-table-column label="父表" min-width="180"><template #default="{ row }"><el-select v-model="row.parentTable" filterable @change="selectRelationTable(row, 'parent')"><el-option v-for="table in tableOptions" :key="table.tableName" :label="table.tableName" :value="table.tableName" :disabled="table.tableName === row.childTable"/></el-select></template></el-table-column><el-table-column label="父表关联键" min-width="170"><template #default="{ row }"><el-select v-model="row.parentField" filterable :disabled="!row.parentTable"><el-option v-for="field in tableFields(row.parentTable)" :key="field.fieldName" :label="field.fieldName" :value="field.fieldName"/></el-select></template></el-table-column><el-table-column label="子表" min-width="180"><template #default="{ row }"><el-select v-model="row.childTable" filterable @change="selectRelationTable(row, 'child')"><el-option v-for="table in tableOptions" :key="table.tableName" :label="table.tableName" :value="table.tableName" :disabled="table.tableName === row.parentTable"/></el-select></template></el-table-column><el-table-column label="子表关联键" min-width="170"><template #default="{ row }"><el-select v-model="row.childField" filterable :disabled="!row.childTable"><el-option v-for="field in tableFields(row.childTable)" :key="field.fieldName" :label="field.fieldName" :value="field.fieldName"/></el-select></template></el-table-column><el-table-column label="操作" width="90"><template #default="{ $index }"><el-button link type="danger" @click="model.entityRelations.splice($index, 1)">删除</el-button></template></el-table-column></el-table></template>
    <template v-else>
      <el-alert type="info" :closable="false" title="平台在此决定租户 ABAC 权限包可配置的行级方向与可见方式。"/>
      <div class="capability-grid">
        <section class="row-capability-section">
          <h3>行级组件</h3>
          <el-checkbox-group v-model="model.abacCapabilities.rowOptions" class="row-capability-list">
            <div class="row-capability-item"><div><b>父组织</b><small>数据行所属节点的所有父节点用户</small></div><span><el-checkbox value="PARENT_ALL">全部可见</el-checkbox><el-checkbox value="PARENT_USER">用户级可见</el-checkbox></span></div>
            <div class="row-capability-item"><div><b>本层组织</b><small>与数据行挂载在同一节点的用户</small></div><span><el-checkbox value="SELF_ALL">全部可见</el-checkbox><el-checkbox value="SELF_USER">用户级可见</el-checkbox></span></div>
            <div class="row-capability-item"><div><b>子组织</b><small>数据行所属节点的所有子节点用户</small></div><span><el-checkbox value="CHILD_ALL">全部可见</el-checkbox><el-checkbox value="CHILD_USER">用户级可见</el-checkbox></span></div>
          </el-checkbox-group>
        </section>
        <section>
          <h3>列级条件</h3>
          <el-checkbox-group v-model="model.abacCapabilities.columnConditions"><el-checkbox value="TRUSTED_NETWORK">可信内网</el-checkbox><el-checkbox value="TIME_RANGE">时间段</el-checkbox><el-checkbox value="DEVICE_TYPE">设备类型</el-checkbox><el-checkbox value="BROWSER">浏览器</el-checkbox></el-checkbox-group>
        </section>
      </div>
    </template>
  </section>
  <el-dialog v-model="roleDialog" :title="roleDraft.id ? '编辑平台通用角色' : '新增平台通用角色'" width="480"><el-form label-position="top" @submit.prevent="savePlatformRole"><el-form-item label="角色编码" required><el-input v-model="roleDraft.code" maxlength="64" :disabled="Boolean(roleDraft.id)" placeholder="例如 SALES_MANAGER_TEMPLATE"/></el-form-item><el-form-item label="角色名称" required><el-input v-model="roleDraft.name" maxlength="128" placeholder="例如 销售经理模板"/></el-form-item><el-form-item label="状态"><el-select v-model="roleDraft.status"><el-option label="启用" value="ACTIVE"/><el-option label="停用" value="DISABLED"/></el-select></el-form-item><el-form-item label="说明"><el-input v-model="roleDraft.description" type="textarea" maxlength="512" show-word-limit placeholder="平台通用角色模板"/></el-form-item></el-form><template #footer><el-button @click="roleDialog = false">取消</el-button><el-button type="primary" :loading="roleSaving" @click="savePlatformRole">{{ roleDraft.id ? '保存' : '创建' }}</el-button></template></el-dialog>
  <el-dialog v-model="actionDialog" :title="`关联动作 · ${actionBinding.resource?.name || ''}`" width="520"><el-alert type="info" :closable="false" title="仅可选择“动作类型”页面已配置的动作；保存后角色权限配置只能为该资源勾选这些动作。"/><el-checkbox-group v-model="actionBinding.actionCodes" class="action-check-list"><el-checkbox v-for="action in model.actions" :key="action.actionCode" :label="action.actionCode" :disabled="action.status !== 'ACTIVE'">{{ action.name }}（{{ action.actionCode }}）</el-checkbox></el-checkbox-group><template #footer><el-button @click="actionDialog = false">取消</el-button><el-button type="primary" :loading="saving" @click="saveActionBinding">保存关联</el-button></template></el-dialog>
  <el-dialog v-model="dialog" :title="section === 'actions' ? '新增动作类型' : '新增资源类型'" width="480"><el-form label-position="top"><template v-if="section === 'actions'"><el-form-item label="动作编码"><el-input v-model="draft.actionCode" placeholder="例如 PUBLISH"/></el-form-item></template><template v-else><el-form-item label="资源编码"><el-input v-model="draft.resourceType" placeholder="例如 vehicle"/></el-form-item><el-form-item label="所属服务"><el-input v-model="draft.ownerService" placeholder="cargo-vehicle-service"/></el-form-item><el-form-item label="启用 ABAC"><el-switch v-model="draft.abacProtected"/></el-form-item></template><el-form-item label="名称"><el-input v-model="draft.name"/></el-form-item><el-form-item label="说明"><el-input v-model="draft.description" type="textarea"/></el-form-item></el-form><template #footer><el-button @click="dialog = false">取消</el-button><el-button type="primary" @click="add">保存</el-button></template></el-dialog>
</template>

<style scoped>.workspace{padding:18px}.workspace :deep(.el-alert){margin-bottom:16px}.heading-actions{display:flex;gap:10px}.muted{margin-left:14px;color:var(--el-text-color-secondary);font-size:12px}.action-tag{margin:2px}.action-check-list{display:grid;gap:12px;margin-top:18px}.entity-meta{display:flex;align-items:center;gap:12px;padding:0 0 12px;color:var(--el-text-color-secondary);font-size:12px}.entity-meta .el-switch{margin-left:auto}.scan-toolbar{display:grid;grid-template-columns:minmax(320px,1fr) auto;gap:12px;margin-bottom:16px}.scan-result{min-height:150px;padding:14px;border:1px solid var(--el-border-color);border-radius:8px;background:var(--el-fill-color-extra-light)}.scan-summary{display:flex;align-items:center;gap:12px;margin-bottom:12px}.scan-summary span{color:var(--el-text-color-secondary);font-size:12px}.scan-table-header,.scan-table-title{display:grid;grid-template-columns:minmax(0,1fr) 120px 120px;align-items:center;gap:12px}.scan-table-header{width:calc(100% - 32px);padding:0 0 8px 36px;color:var(--el-text-color-secondary);font-size:13px;font-weight:600}.scan-table-header span:not(:first-child){text-align:right}.scan-table-title{width:calc(100% - 32px)}.scan-table-title .el-switch{justify-self:end}.mask-select--partial :deep(.el-select__selected-item){color:var(--el-color-warning)}.mask-select--full :deep(.el-select__selected-item){color:var(--el-color-danger)}.capability-grid{display:grid;grid-template-columns:minmax(0,2fr) minmax(260px,1fr);gap:16px}.capability-grid section{padding:18px;border:1px solid var(--el-border-color);border-radius:8px}.capability-grid h3{margin-top:0}.capability-grid .el-checkbox-group{display:grid;gap:12px}.row-capability-list{gap:0!important}.row-capability-item{display:grid;grid-template-columns:minmax(220px,1fr) auto;align-items:center;gap:18px;padding:16px 0;border-bottom:1px solid var(--el-border-color-lighter)}.row-capability-item:last-child{border-bottom:0}.row-capability-item>div{display:grid;gap:5px}.row-capability-item small{color:var(--el-text-color-secondary)}.row-capability-item>span{display:flex;gap:20px}.row-capability-item .el-checkbox{margin-right:0}.capability-grid .el-select{width:100%}@media(max-width:1000px){.capability-grid{grid-template-columns:1fr}.row-capability-item{grid-template-columns:1fr}.row-capability-item>span{flex-wrap:wrap}}@media(max-width:800px){.scan-toolbar{grid-template-columns:1fr}.scan-table-header,.scan-table-title{grid-template-columns:minmax(0,1fr) 100px 100px}}</style>
<style scoped>
.row-capability-item { font-size: 14px; line-height: 1.5; }
.row-capability-item small { font-size: 12px; line-height: 1.4; }
</style>
<style>.mask-option--partial{color:var(--el-color-warning)!important}.mask-option--full{color:var(--el-color-danger)!important}</style>
