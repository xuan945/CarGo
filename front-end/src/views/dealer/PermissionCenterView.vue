<script setup>
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { Plus, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import MockNotice from '@/components/MockNotice.vue'
import { organizationApi, permissionApi } from '@/api/resources'
import { notifyError } from '@/api/http'
import { useOrganizationStore } from '@/stores/organization'

const props = defineProps({ section: { type: String, default: 'roles' } })
const organization = useOrganizationStore()
const loading = ref(false)
const roles = ref([])
const bindings = ref([])
const catalog = ref({ actions: [], resources: [], entities: [] })
const packages = ref([])
const schemaSnapshots = ref([])
const abacSchemaSnapshot = ref({ tables: [] })
const sensitiveFields = ref({ id: null, version: 0, sourceSnapshotId: '', entities: [] })
const tenantUsers = ref([])
const memberships = ref([])
const selectedRole = ref(null)
const rolePairs = ref([])
const roleDialog = ref(false)
const roleConfigDialog = ref(false)
const editingPackage = ref(null)
const bindingKeyword = ref('')
const organizationBindingTable = ref(null)
const userBindingTable = ref(null)
const selectedBindingOrganizations = ref([])
const selectedBindingUsers = ref([])
// Element Plus 在 clearSelection/toggleRowSelection 时也会触发 selection-change。
// 恢复编辑中的历史选择不应被当作用户主动取消绑定。
const restoringBindingSelections = ref(false)
const memberDialog = ref(false)
const addingMember = ref(false)
const memberSearch = ref('')
const memberCandidates = ref([])
const filters = reactive({ keyword: '', organizationId: '', roleId: '' })
const roleForm = reactive({ code: '', name: '', description: '', scopeType: 'TENANT' })
const memberForm = reactive({
  userId: null,
  username: '',
  fullName: '',
  organizationId: null,
  roleIds: [],
})
const packageForm = reactive({
  id: null,
  code: '',
  name: '',
  description: '',
  schemaSnapshotId: '',
  status: 'ACTIVE',
  version: 0,
  rowRules: [],
  columnRules: [],
  organizationIds: [],
  userIds: [],
})
const labels = {
  roles: '角色绑定',
  rbac: 'RBAC 权限策略',
  abac: 'ABAC 权限包',
  sensitive: 'ABAC 实体敏感字段',
}
const title = computed(() => labels[props.section])
const maskToneClass = (strategy) => {
  if (strategy === 'FULL_MASK') return 'mask-select--full'
  if (strategy === 'PARTIAL_MASK') return 'mask-select--partial'
  return 'mask-select--none'
}
const flatOrganizations = computed(() => {
  const visit = (nodes = []) => nodes.flatMap((node) => [node, ...visit(node.children)])
  return visit(organization.tree)
})
const organizationName = (id) =>
  flatOrganizations.value.find((item) => Number(item.id) === Number(id))?.name || `组织 #${id}`
const activeRoles = computed(() => roles.value.filter((item) => item.status === 'ACTIVE'))
const sensitiveEntities = computed(() => sensitiveFields.value.entities || [])
const childTables = computed(
  () =>
    new Set(
      (catalog.value.entityRelations || [])
        .filter((item) => item.status === 'ACTIVE')
        .map((item) => item.childTable),
    ),
)
const tableVisibility = computed(
  () => new Map((abacSchemaSnapshot.value.tables || []).map((table) => [table.tableName, table])),
)
const rowEntities = computed(() =>
  (catalog.value.entities || []).filter(
    (entity) =>
      entity.status === 'ACTIVE' &&
      tableVisibility.value.get(entity.tableName)?.rowRuleVisible === true &&
      !childTables.value.has(entity.tableName),
  ),
)
const columnEntities = computed(() =>
  (catalog.value.entities || []).filter(
    (entity) =>
      entity.status === 'ACTIVE' &&
      tableVisibility.value.get(entity.tableName)?.columnRuleVisible === true &&
      !childTables.value.has(entity.tableName),
  ),
)
const exposedRowOptions = computed(
  () => new Set(catalog.value.abacCapabilities?.rowOptions || []),
)
const rowModeLabels = { NONE: '不开放', ALL: '全部可见', USER: '用户级可见' }
const rowDirections = [
  { key: 'parentMode', code: 'PARENT', label: '父组织' },
  { key: 'selfMode', code: 'SELF', label: '本层组织' },
  { key: 'childMode', code: 'CHILD', label: '子组织' },
]
const modesForDirection = (code) => ['ALL', 'USER'].filter(
  (mode) => exposedRowOptions.value.has(`${code}_${mode}`),
)
const visibleRowDirections = computed(() => rowDirections.filter(
  (direction) => modesForDirection(direction.code).length > 0,
))
const bindingOrganizations = computed(() =>
  flatOrganizations.value.map((item) => ({
    id: item.id,
    name: item.name,
    orgType: item.orgType,
    status: item.status,
  })),
)
const filteredBindingOrganizations = computed(() => {
  const keyword = bindingKeyword.value.trim().toLowerCase()
  return bindingOrganizations.value.filter(
    (item) => !keyword || item.name.toLowerCase().includes(keyword),
  )
})
const filteredBindingUsers = computed(() => {
  const keyword = bindingKeyword.value.trim().toLowerCase()
  return tenantUsers.value.filter(
    (user) =>
      !keyword ||
      user.username.toLowerCase().includes(keyword) ||
      (user.fullName || '').toLowerCase().includes(keyword),
  )
})
const memberRows = computed(() =>
  tenantUsers.value.map((user) => {
    const userMemberships = memberships.value.filter(
      (item) => Number(item.userId) === Number(user.id),
    )
    const userBindings = bindings.value.filter((item) => Number(item.userId) === Number(user.id))
    const roleItems = userBindings
      .map((binding) => ({
        ...roles.value.find((role) => Number(role.id) === Number(binding.roleId)),
        binding,
      }))
      .filter((item) => item.id)
    return { ...user, memberships: userMemberships, bindings: userBindings, roleItems }
  }),
)
const filteredMembers = computed(() =>
  memberRows.value.filter((row) => {
    const keyword = filters.keyword.trim().toLowerCase()
    const matchesKeyword =
      !keyword ||
      row.username.toLowerCase().includes(keyword) ||
      (row.fullName || '').toLowerCase().includes(keyword)
    const matchesOrganization =
      filters.organizationId === '' ||
      (filters.organizationId === 'UNASSIGNED'
        ? !row.memberships.length
        : row.memberships.some(
            (item) => Number(item.organizationId) === Number(filters.organizationId),
          ))
    const matchesRole =
      filters.roleId === '' ||
      (filters.roleId === 'UNASSIGNED'
        ? !row.roleItems.length
        : row.roleItems.some((item) => Number(item.id) === Number(filters.roleId)))
    return matchesKeyword && matchesOrganization && matchesRole
  }),
)

async function load() {
  loading.value = true
  try {
    const [roleList, bindingList, model, packageList, snapshots, users, tenantSensitiveFields] =
      await Promise.all([
        permissionApi.roles(),
        permissionApi.bindings(),
        permissionApi.catalog(),
        permissionApi.abacPackages(),
        permissionApi.abacSchemaSnapshots(),
        organizationApi.tenantUsers(),
        permissionApi.sensitiveFields(),
      ])
    roles.value = roleList
    bindings.value = bindingList
    catalog.value = model
    packages.value = packageList
    schemaSnapshots.value = snapshots
    tenantUsers.value = users
    sensitiveFields.value = tenantSensitiveFields
    abacSchemaSnapshot.value = snapshots.length
      ? await permissionApi.abacSchemaSnapshot(snapshots[0].snapshotId)
      : { tables: [] }
    const pages = await Promise.all(
      flatOrganizations.value.map((item) =>
        organizationApi.memberships(item.id, { page: 1, pageSize: 100 }),
      ),
    )
    memberships.value = pages.flatMap((page) => page.items || [])
    if (!selectedRole.value && roleList.length) await chooseRole(roleList[0])
  } catch (error) {
    notifyError(error)
  } finally {
    loading.value = false
  }
}
const isCurrentModelPair = (pair) =>
  catalog.value.resources.some(
    (resource) =>
      resource.status === 'ACTIVE' &&
      resource.resourceType === pair.resourceType &&
      resourceActions(resource).some((action) => action.actionCode === pair.actionCode),
  )
async function chooseRole(role) {
  selectedRole.value = role
  try {
    rolePairs.value = (await permissionApi.rolePermissions(role.id)).filter(isCurrentModelPair)
  } catch (error) {
    notifyError(error)
  }
}
const checked = (resourceType, actionCode) =>
  rolePairs.value.some(
    (item) => item.resourceType === resourceType && item.actionCode === actionCode,
  )
function togglePair(resourceType, actionCode, value) {
  const index = rolePairs.value.findIndex(
    (item) => item.resourceType === resourceType && item.actionCode === actionCode,
  )
  if (value && index < 0) rolePairs.value.push({ resourceType, actionCode })
  if (!value && index >= 0) rolePairs.value.splice(index, 1)
}
const resourceActions = (resource) =>
  catalog.value.actions.filter(
    (item) => item.status === 'ACTIVE' && (resource.actionCodes || []).includes(item.actionCode),
  )
const allActionsChecked = (resource) => {
  const actions = resourceActions(resource)
  return (
    actions.length > 0 &&
    actions.every((action) => checked(resource.resourceType, action.actionCode))
  )
}
function toggleAllActions(resource, value) {
  resourceActions(resource).forEach((action) =>
    togglePair(resource.resourceType, action.actionCode, value),
  )
}
async function savePairs() {
  try {
    rolePairs.value = rolePairs.value.filter(isCurrentModelPair)
    await permissionApi.saveRolePermissions(selectedRole.value.id, rolePairs.value)
    ElMessage.success('RBAC 策略已保存')
  } catch (error) {
    notifyError(error)
  }
}
async function saveRole() {
  try {
    await permissionApi.createRole({ ...roleForm, scopeType: 'TENANT' })
    roleDialog.value = false
    Object.assign(roleForm, { code: '', name: '', description: '', scopeType: 'TENANT' })
    await load()
    ElMessage.success('租户角色已创建，可用于当前租户所有组织层级')
  } catch (error) {
    notifyError(error)
  }
}
function openMember(row) {
  Object.assign(memberForm, {
    userId: row.id,
    username: row.username,
    fullName: row.fullName || row.username,
    organizationId: row.memberships[0]?.organizationId || null,
    roleIds: [...new Set(row.roleItems.map((item) => item.id))],
  })
  memberDialog.value = true
}
async function searchMembers() {
  if (!memberSearch.value.trim()) return
  try {
    memberCandidates.value = await organizationApi.searchAllUsers(memberSearch.value.trim())
  } catch (error) {
    notifyError(error)
  }
}
function selectCandidate(user) {
  addingMember.value = false
  memberCandidates.value = []
  memberSearch.value = ''
  openMember({ ...user, memberships: [], roleItems: [] })
}
async function saveMember() {
  if (memberForm.roleIds.length && !memberForm.organizationId) {
    return ElMessage.warning('请先为成员选择至少一个组织，再绑定角色')
  }
  const original = memberRows.value.find(
    (item) => Number(item.id) === Number(memberForm.userId),
  ) || { memberships: [], bindings: [] }
  try {
    // 全量搜索选择的用户可能尚未加入当前租户；先建立租户关系，才能在“未分配”状态下出现在成员列表。
    await organizationApi.addUserToCurrentTenant(Number(memberForm.userId))
    const desiredOrganizations = memberForm.organizationId
      ? [Number(memberForm.organizationId)]
      : []
    await Promise.all(
      original.memberships
        .filter((item) => !desiredOrganizations.includes(Number(item.organizationId)))
        .map((item) => organizationApi.removeMembership(item.membershipId)),
    )
    await Promise.all(
      desiredOrganizations
        .filter((id) => !original.memberships.some((item) => Number(item.organizationId) === id))
        .map((organizationId) =>
          organizationApi.addMember(organizationId, { userId: Number(memberForm.userId) }),
        ),
    )
    const desiredBindings = desiredOrganizations.flatMap((organizationId) =>
      memberForm.roleIds.map((roleId) => ({ organizationId, roleId: Number(roleId) })),
    )
    await Promise.all(
      original.bindings
        .filter(
          (item) =>
            !desiredBindings.some(
              (desired) =>
                desired.organizationId === Number(item.organizationId) &&
                desired.roleId === Number(item.roleId),
            ),
        )
        .map((item) => permissionApi.deleteBinding(item.id)),
    )
    await Promise.all(
      desiredBindings
        .filter(
          (desired) =>
            !original.bindings.some(
              (item) =>
                desired.organizationId === Number(item.organizationId) &&
                desired.roleId === Number(item.roleId),
            ),
        )
        .map((item) => permissionApi.createBinding({ userId: Number(memberForm.userId), ...item })),
    )
    await load()
    const missingBindings = desiredBindings.filter(
      (desired) =>
        !bindings.value.some(
          (item) =>
            Number(item.userId) === Number(memberForm.userId) &&
            Number(item.organizationId) === desired.organizationId &&
            Number(item.roleId) === desired.roleId &&
            item.status === 'ACTIVE',
        ),
    )
    if (missingBindings.length) {
      throw new Error('角色绑定没有更新成功，请刷新页面后重试。')
    }
    memberDialog.value = false
    ElMessage.success('成员组织与角色已更新')
  } catch (error) {
    notifyError(error)
  }
}
async function removeMember(row) {
  try {
    await ElMessageBox.confirm(
      `将移除 ${row.fullName || row.username}（账号：${row.username}）在当前租户中的所有组织和角色关联，账号不会被删除。`,
      '移除成员关联',
      { type: 'warning' },
    )
    await Promise.all(row.bindings.map((item) => permissionApi.deleteBinding(item.id)))
    await Promise.all(
      row.memberships.map((item) => organizationApi.removeMembership(item.membershipId)),
    )
    await load()
    ElMessage.success('成员关联已移除')
  } catch (error) {
    if (error !== 'cancel') notifyError(error)
  }
}
async function openPackage(item) {
  const draft = item
    ? JSON.parse(JSON.stringify(item))
    : {
        id: null,
        code: '',
        name: '',
        description: '',
        schemaSnapshotId:
          sensitiveFields.value.sourceSnapshotId || schemaSnapshots.value[0]?.snapshotId || '',
        status: 'ACTIVE',
        version: 0,
        rowRules: [],
        columnRules: [],
        bindings: [],
      }
  draft.organizationIds = [
    ...new Set(
      (draft.bindings || [])
        .filter((binding) => binding.subjectType === 'ORGANIZATION')
        .map((binding) => Number(binding.subjectId)),
    ),
  ]
  draft.userIds = [
    ...new Set(
      (draft.bindings || [])
        .filter((binding) => binding.subjectType === 'USER')
        .map((binding) => Number(binding.subjectId)),
    ),
  ]
  const rowByEntity = new Map((draft.rowRules || []).map((rule) => [Number(rule.entityId), rule]))
  draft.rowRules = rowEntities.value.map(
    (entity) => {
      const existing = rowByEntity.get(Number(entity.id))
      const rule = existing
        ? { ...existing }
        : { entityId: entity.id, parentMode: 'NONE', selfMode: modesForDirection('SELF')[0] || 'NONE', childMode: 'NONE', ownershipField: '' }
      rule.parentMode ||= 'NONE'
      rule.selfMode ||= 'NONE'
      rule.childMode ||= 'NONE'
      rule.ownershipField ||= rule.userField || recommendedOwnershipField(rule)
      delete rule.userField
      delete rule.scopeType
      delete rule.parentVisible
      return rule
    },
  )
  const columnByEntity = new Map(
    (draft.columnRules || []).map((rule) => [Number(rule.entityId), rule]),
  )
  draft.columnRules = columnEntities.value.map(
    (entity) =>
      columnByEntity.get(Number(entity.id)) || {
        entityId: entity.id,
        trustedNetworkOnly: false,
        timeRanges: [],
        pcOnly: false,
        chromiumBrowserOnly: false,
      },
  )
  Object.assign(packageForm, draft)
  selectedBindingOrganizations.value = [...draft.organizationIds]
  selectedBindingUsers.value = [...draft.userIds]
  bindingKeyword.value = ''
  editingPackage.value = item || {}
  await nextTick()
  restoreBindingSelections()
}
const entityName = (entityId) => {
  const entity = (catalog.value.entities || []).find((item) => Number(item.id) === Number(entityId))
  return entity ? entity.tableName : `实体 #${entityId}`
}
const childRelations = (entityId) => {
  const tableName = (catalog.value.entities || []).find(
    (item) => Number(item.id) === Number(entityId),
  )?.tableName
  return (catalog.value.entityRelations || []).filter(
    (relation) => relation.status === 'ACTIVE' && relation.parentTable === tableName,
  )
}
const childTableNames = (entityId) =>
  childRelations(entityId).map((relation) => relation.childTable)
const entityFields = (entityId) =>
  catalog.value.entities.find((item) => Number(item.id) === Number(entityId))?.fields || []
const entityUserFields = (entityId) =>
  catalog.value.entities.find((item) => Number(item.id) === Number(entityId))?.userFields || []
const recommendedOwnershipField = (rule) => {
  const fieldNames = entityFields(rule.entityId).map((field) => field.fieldName)
  return entityUserFields(rule.entityId)[0] || fieldNames.find((field) => field === 'user_id') || ''
}
const orderedEntityFields = (entityId) => {
  const rule = { entityId }
  const recommended = recommendedOwnershipField(rule)
  return [...entityFields(entityId)].sort((left, right) => {
    if (left.fieldName === recommended) return -1
    if (right.fieldName === recommended) return 1
    return left.fieldName.localeCompare(right.fieldName)
  })
}
function applyRecommendedOwnershipField(rule) {
  if ([rule.parentMode, rule.selfMode, rule.childMode].includes('USER')) {
    rule.ownershipField ||= recommendedOwnershipField(rule)
  } else {
    rule.ownershipField = ''
  }
}
const hasUserMode = (rule) => [rule.parentMode, rule.selfMode, rule.childMode].includes('USER')
function addTimeRange(rule) {
  rule.timeRanges ||= []
  rule.timeRanges.push({ start: '09:00', end: '18:00' })
}
async function pullSensitiveFieldSettings() {
  try {
    sensitiveFields.value = await permissionApi.pullSensitiveFields()
    ElMessage.success(`已拉取业务建模器实体结构 v${sensitiveFields.value.version}`)
  } catch (error) {
    notifyError(error)
  }
}
async function saveSensitiveFieldSettings() {
  try {
    sensitiveFields.value = await permissionApi.saveSensitiveFields(
      JSON.parse(JSON.stringify(sensitiveFields.value)),
    )
    ElMessage.success('敏感字段配置已保存')
  } catch (error) {
    notifyError(error)
  }
}
function bindingOwner(subjectType, subjectId) {
  return packages.value.find(
    (item) =>
      Number(item.id) !== Number(packageForm.id) &&
      (item.bindings || []).some(
        (binding) =>
          binding.subjectType === subjectType && Number(binding.subjectId) === Number(subjectId),
      ),
  )
}
function bindingStatus(subjectType, subjectId) {
  const selectedIds =
    subjectType === 'ORGANIZATION' ? selectedBindingOrganizations.value : selectedBindingUsers.value
  const belongsToCurrentPackage = selectedIds.includes(Number(subjectId))
  if (belongsToCurrentPackage) return '当前权限包'
  return bindingOwner(subjectType, subjectId)?.name || ''
}
function canSelectOrganizationBinding(row) {
  return !bindingOwner('ORGANIZATION', row.id)
}
function canSelectUserBinding(row) {
  return !bindingOwner('USER', row.id)
}
function updateOrganizationBindingSelection(rows) {
  if (restoringBindingSelections.value) return
  const visibleIds = new Set(filteredBindingOrganizations.value.map((row) => Number(row.id)))
  selectedBindingOrganizations.value = [
    ...new Set([
      ...selectedBindingOrganizations.value.filter((id) => !visibleIds.has(id)),
      ...rows.map((row) => Number(row.id)),
    ]),
  ]
  packageForm.organizationIds = [...selectedBindingOrganizations.value]
}
function updateUserBindingSelection(rows) {
  if (restoringBindingSelections.value) return
  const visibleIds = new Set(filteredBindingUsers.value.map((row) => Number(row.id)))
  selectedBindingUsers.value = [
    ...new Set([
      ...selectedBindingUsers.value.filter((id) => !visibleIds.has(id)),
      ...rows.map((row) => Number(row.id)),
    ]),
  ]
  packageForm.userIds = [...selectedBindingUsers.value]
}
function restoreBindingSelections() {
  restoringBindingSelections.value = true
  try {
    organizationBindingTable.value?.clearSelection()
    userBindingTable.value?.clearSelection()
    filteredBindingOrganizations.value.forEach((row) => {
      if (selectedBindingOrganizations.value.includes(Number(row.id)))
        organizationBindingTable.value?.toggleRowSelection(row, true)
    })
    filteredBindingUsers.value.forEach((row) => {
      if (selectedBindingUsers.value.includes(Number(row.id)))
        userBindingTable.value?.toggleRowSelection(row, true)
    })
  } finally {
    restoringBindingSelections.value = false
  }
}
async function savePackage() {
  try {
    const {
      organizationIds = [],
      userIds = [],
      ...document
    } = JSON.parse(JSON.stringify(packageForm))
    document.bindings = [
      ...organizationIds
        .map(Number)
        .filter(Number.isFinite)
        .map((subjectId) => ({ subjectType: 'ORGANIZATION', subjectId })),
      ...userIds
        .map(Number)
        .filter(Number.isFinite)
        .map((subjectId) => ({ subjectType: 'USER', subjectId })),
    ]
    await permissionApi.saveAbacPackage(document)
    editingPackage.value = null
    await load()
    ElMessage.success('ABAC 权限包已保存')
  } catch (error) {
    notifyError(error)
  }
}
async function deletePackage(item) {
  try {
    await ElMessageBox.confirm('删除权限包会解除其组织和用户绑定。', '删除权限包', {
      type: 'warning',
    })
    await permissionApi.deleteAbacPackage(item.id)
    await load()
  } catch (error) {
    if (error !== 'cancel') notifyError(error)
  }
}
watch(bindingKeyword, async () => {
  await nextTick()
  restoreBindingSelections()
})
watch(
  () => props.section,
  () => {
    roleDialog.value = false
    roleConfigDialog.value = false
    memberDialog.value = false
    editingPackage.value = null
  },
)
onMounted(load)
</script>

<template>
  <div class="page-heading">
    <div>
      <h1>{{ title }}</h1>
      <p>角色绑定、RBAC 与 ABAC 分别配置；前端不参与运行时授权或数据脱敏决策。</p>
    </div>
    <el-button v-if="section === 'roles'" type="primary" @click="roleConfigDialog = true"
      >配置角色</el-button
    ><el-button
      v-if="section === 'rbac'"
      type="primary"
      :disabled="!selectedRole"
      @click="savePairs"
      >保存策略</el-button
    ><el-button v-if="section === 'abac'" type="primary" :icon="Plus" @click="openPackage()"
      >新增权限包</el-button
    >
  </div>
  <MockNotice />
  <div v-if="section === 'sensitive'" class="sensitive-toolbar">
    <el-button @click="pullSensitiveFieldSettings">拉取最新实体结构</el-button
    ><el-button
      type="primary"
      :disabled="!sensitiveEntities.length"
      @click="saveSensitiveFieldSettings"
      >保存配置</el-button
    >
  </div>
  <section v-loading="loading" class="surface permission">
    <template v-if="section === 'roles'"
      ><div class="member-toolbar">
        <div class="member-filters">
          <el-input v-model="filters.keyword" clearable placeholder="用户姓名或账号" /><el-select
            v-model="filters.organizationId"
            clearable
            placeholder="组织"
            ><el-option label="未分配" value="UNASSIGNED" /><el-option
              v-for="item in flatOrganizations"
              :key="item.id"
              :label="item.name"
              :value="item.id" /></el-select
          ><el-select v-model="filters.roleId" clearable placeholder="角色"
            ><el-option label="未分配" value="UNASSIGNED" /><el-option
              v-for="role in roles"
              :key="role.id"
              :label="role.name"
              :value="role.id"
          /></el-select>
        </div>
        <el-button type="primary" :icon="Plus" @click="addingMember = true">添加成员</el-button>
      </div>
      <el-table :data="filteredMembers" empty-text="当前租户暂无成员"
        ><el-table-column label="用户" min-width="190"
          ><template #default="{ row }"
            ><b>{{ row.fullName || row.username }}</b
            ><span class="member-id">账号：{{ row.username }}</span></template
          ></el-table-column
        ><el-table-column label="所属组织" min-width="190"
          ><template #default="{ row }"
            ><el-tag
              v-for="item in row.memberships"
              :key="item.membershipId"
              class="data-tag"
              effect="plain"
              >{{ organizationName(item.organizationId) }}</el-tag
            ><span v-if="!row.memberships.length" class="muted">未分配</span></template
          ></el-table-column
        ><el-table-column label="拥有角色" min-width="250"
          ><template #default="{ row }"
            ><template v-for="item in row.roleItems" :key="item.binding.id"
              ><el-tag
                class="data-tag"
                effect="plain"
                :type="item.scopeType === 'PLATFORM' ? 'warning' : 'success'"
                >{{ item.name }} · {{ item.scopeType === 'PLATFORM' ? '平台级' : '租户级' }}</el-tag
              ></template
            ><span v-if="!row.roleItems.length" class="muted">未分配</span></template
          ></el-table-column
        ><el-table-column label="操作" width="150" fixed="right"
          ><template #default="{ row }"
            ><el-button link type="primary" @click="openMember(row)">编辑</el-button
            ><el-button link type="danger" @click="removeMember(row)">删除</el-button></template
          ></el-table-column
        ></el-table
      ></template
    >
    <template v-else-if="section === 'rbac'"
      ><div class="rbac-layout">
        <aside>
          <h3>角色</h3>
          <button
            v-for="role in roles"
            :key="role.id"
            :class="{ active: selectedRole?.id === role.id }"
            @click="chooseRole(role)"
          >
            <b>{{ role.name }}</b
            ><small>{{ role.code }}</small>
          </button>
        </aside>
        <main>
          <el-empty v-if="!selectedRole" description="选择一个角色配置资源—动作策略" /><template
            v-else
            ><h3>{{ selectedRole.name }} 的策略行</h3>
            <el-table :data="catalog.resources"
              ><el-table-column prop="name" label="资源" min-width="150" /><el-table-column
                label="全选"
                width="72"
                align="center"
                ><template #default="{ row }"
                  ><el-checkbox
                    v-if="resourceActions(row).length"
                    :model-value="allActionsChecked(row)"
                    :indeterminate="
                      resourceActions(row).some((action) =>
                        checked(row.resourceType, action.actionCode),
                      ) && !allActionsChecked(row)
                    "
                    @change="(value) => toggleAllActions(row, value)" /></template></el-table-column
              ><el-table-column label="可授权动作" min-width="430"
                ><template #default="{ row }"
                  ><div v-if="resourceActions(row).length" class="action-row">
                    <el-checkbox
                      v-for="action in resourceActions(row)"
                      :key="action.actionCode"
                      :model-value="checked(row.resourceType, action.actionCode)"
                      @change="(value) => togglePair(row.resourceType, action.actionCode, value)"
                      >{{ action.name }}（{{ action.actionCode }}）</el-checkbox
                    >
                  </div>
                  <span v-else>该资源尚未关联动作</span></template
                ></el-table-column
              ></el-table
            ></template
          >
        </main>
      </div></template
    >
    <template v-else-if="section === 'abac'"
      ><el-table :data="packages"
        ><el-table-column prop="name" label="权限包" /><el-table-column
          prop="code"
          label="编码"
        /><el-table-column label="行规则" width="100"
          ><template #default="{ row }">{{ row.rowRules?.length || 0 }}</template></el-table-column
        ><el-table-column label="列规则" width="100"
          ><template #default="{ row }">{{
            row.columnRules?.length || 0
          }}</template></el-table-column
        ><el-table-column label="绑定" width="90"
          ><template #default="{ row }">{{ row.bindings?.length || 0 }}</template></el-table-column
        ><el-table-column label="操作" width="150"
          ><template #default="{ row }"
            ><el-button link type="primary" @click="openPackage(row)">编辑</el-button
            ><el-button link type="danger" @click="deletePackage(row)">删除</el-button></template
          ></el-table-column
        ></el-table
      ></template
    >
    <template v-else
      ><div class="sensitive-heading">
        <el-alert
          type="info"
          :closable="false"
          :title="`当前配置对应业务建模器实体结构 v${sensitiveFields.version || 0}；同版本仅修改当前配置，业务建模器发布新版本后才可拉取升级。`"
        /><el-button type="primary" @click="saveSensitiveFieldSettings">保存敏感字段</el-button>
      </div>
      <el-collapse
        ><el-collapse-item v-for="entity in sensitiveEntities" :key="entity.entityId"
          ><template #title
            ><b>{{ entity.tableName }}</b
            ><span class="muted">{{ entity.fields?.length || 0 }} 个字段</span></template
          ><el-table :data="entity.fields" size="small"
            ><el-table-column prop="fieldName" label="字段" /><el-table-column
              label="敏感遮蔽等级"
              width="240"
              ><template #default="{ row }"
                ><el-select v-model="row.maskStrategy" :class="maskToneClass(row.maskStrategy)"
                  ><el-option label="无需遮蔽" value="NONE" class="mask-option--none" /><el-option
                    label="部分遮蔽（遮盖中间 70%）"
                    value="PARTIAL_MASK" class="mask-option--partial" /><el-option
                    label="全部遮蔽"
                    value="FULL_MASK" class="mask-option--full" /></el-select></template></el-table-column></el-table></el-collapse-item></el-collapse
    ></template>
  </section>
  <el-dialog v-model="roleConfigDialog" title="配置角色" width="760"
    ><section class="dialog-section">
      <div class="dialog-heading">
        <h3>租户级角色</h3>
        <el-button type="primary" size="small" :icon="Plus" @click="roleDialog = true"
          >新增租户角色</el-button
        >
      </div>
      <el-table :data="roles.filter((item) => item.scopeType !== 'PLATFORM')"
        ><el-table-column prop="name" label="角色" /><el-table-column
          prop="code"
          label="编码" /><el-table-column prop="description" label="说明"
      /></el-table>
    </section>
    <section class="dialog-section">
      <h3>平台模板角色</h3>
      <el-table :data="roles.filter((item) => item.scopeType === 'PLATFORM')"
        ><el-table-column prop="name" label="角色" /><el-table-column
          prop="code"
          label="编码" /><el-table-column prop="description" label="说明"
      /></el-table></section
  ></el-dialog>
  <el-dialog v-model="roleDialog" title="新增租户自定义角色" width="460"
    ><el-form label-position="top"
      ><el-form-item label="角色编码"><el-input v-model="roleForm.code" /></el-form-item
      ><el-form-item label="角色名称"><el-input v-model="roleForm.name" /></el-form-item
      ><el-alert
        type="info"
        :closable="false"
        title="新角色默认在当前租户的所有组织层级可用。" /><el-form-item
        label="说明"
        class="role-description"
        ><el-input v-model="roleForm.description" type="textarea" /></el-form-item></el-form
    ><template #footer
      ><el-button @click="roleDialog = false">取消</el-button
      ><el-button type="primary" @click="saveRole">创建</el-button></template
    ></el-dialog
  >
  <el-dialog
    v-model="addingMember"
    title="添加成员"
    width="560"
    @closed="memberCandidates = []; memberSearch = ''"
    ><el-input
      v-model="memberSearch"
      placeholder="输入用户 ID、账号或姓名后搜索"
      @keyup.enter="searchMembers"
      ><template #append
        ><el-button :icon="Search" @click="searchMembers">搜索</el-button></template
      ></el-input
    ><el-table v-if="memberCandidates.length" :data="memberCandidates" class="candidate-table"
      ><el-table-column label="用户姓名"
        ><template #default="{ row }">{{ row.fullName || '未填写' }}</template></el-table-column
      ><el-table-column prop="username" label="账号" /><el-table-column
        prop="id"
        label="用户 ID"
        width="110"
      /><el-table-column label="操作" width="100"
        ><template #default="{ row }"
          ><el-button link type="primary" @click="selectCandidate(row)">选择</el-button></template
        ></el-table-column
      ></el-table
    ><el-empty v-else description="请搜索用户；默认不展示用户" :image-size="70"
  /></el-dialog>
  <el-dialog
    v-model="memberDialog"
    :title="`编辑成员：${memberForm.fullName}（账号：${memberForm.username}）`"
    width="620"
    ><el-form label-position="top"
      ><el-form-item label="加入组织"
        ><el-select
          v-model="memberForm.organizationId"
          clearable
          filterable
          placeholder="选择组织"
          style="width: 100%"
          ><el-option
            v-for="item in flatOrganizations"
            :key="item.id"
            :label="item.name"
            :value="item.id" /></el-select></el-form-item
      ><el-form-item label="拥有角色（可多选）"
        ><el-select
          v-model="memberForm.roleIds"
          multiple
          filterable
          placeholder="选择角色"
          style="width: 100%"
          ><el-option
            v-for="role in activeRoles"
            :key="role.id"
            :label="`${role.name}（${role.scopeType === 'PLATFORM' ? '平台级' : '租户级'}）`"
            :value="role.id" /></el-select
      ></el-form-item>
      <p class="muted">同一用户在当前租户只能加入一个组织，所选角色均绑定到该组织。</p></el-form
    ><template #footer
      ><el-button @click="memberDialog = false">取消</el-button
      ><el-button type="primary" @click="saveMember">保存</el-button></template
    ></el-dialog
  >
  <el-dialog
    v-model="editingPackage"
    :title="packageForm.id ? '编辑 ABAC 权限包' : '新增 ABAC 权限包'"
    width="900"
    ><el-form label-position="top"
      ><div class="two">
        <el-form-item label="编码"><el-input v-model="packageForm.code" /></el-form-item
        ><el-form-item label="名称"><el-input v-model="packageForm.name" /></el-form-item>
      </div>
      <el-form-item label="说明"><el-input v-model="packageForm.description" /></el-form-item>
      <h3>行级规则</h3>
      <p class="muted block-muted">行级规则站在数据表行视角，独立配置行所属节点的父组织、本层组织和子组织用户可见方式。</p>
      <el-collapse
        ><el-collapse-item
          v-for="rule in packageForm.rowRules"
          :key="rule.entityId"
          ><template #title
            ><span>{{ entityName(rule.entityId) }}</span
            ><el-tag
              v-for="tableName in childTableNames(rule.entityId)"
              :key="tableName"
              size="small"
              effect="plain"
              class="inherited-table-tag"
              >子表继承 {{ tableName }}</el-tag
            ></template
          ><div class="direction-rules">
            <div v-for="direction in visibleRowDirections" :key="direction.key" class="direction-rule"><span>{{ direction.label }}</span><el-select v-model="rule[direction.key]" @change="applyRecommendedOwnershipField(rule)"><el-option label="不开放" value="NONE"/><el-option v-for="mode in modesForDirection(direction.code)" :key="mode" :label="rowModeLabels[mode]" :value="mode"/></el-select></div>
            <el-select
              v-if="hasUserMode(rule)"
              v-model="rule.ownershipField"
              placeholder="选择用户级权限归属字段"
              ><el-option
                v-for="field in orderedEntityFields(rule.entityId)"
                :key="field.fieldName"
                :label="field.fieldName"
                :value="field.fieldName"
                ><span>{{ field.fieldName }}</span><el-tag v-if="field.fieldName === recommendedOwnershipField(rule)" size="small" type="success" effect="plain">推荐</el-tag
            ></el-option></el-select></div></el-collapse-item
      ></el-collapse>
      <h3>列级规则</h3>
      <p class="muted block-muted">
        仅显示已配置敏感遮蔽的表；选择的条件必须全部满足才返回配置值，否则执行全部遮蔽。
      </p>
      <el-collapse
        ><el-collapse-item
          v-for="rule in packageForm.columnRules"
          :key="rule.entityId"
          ><template #title
            ><span>{{ entityName(rule.entityId) }}</span
            ><el-tag
              v-for="tableName in childTableNames(rule.entityId)"
              :key="tableName"
              size="small"
              effect="plain"
              class="inherited-table-tag"
              >子表继承 {{ tableName }}</el-tag
            ></template
          ><div class="condition-list">
            <el-checkbox v-model="rule.trustedNetworkOnly">可信 ZeroTier 内网</el-checkbox
            ><el-checkbox v-model="rule.pcOnly">仅 PC 设备</el-checkbox
            ><el-checkbox v-model="rule.chromiumBrowserOnly">仅 Edge / Chrome 浏览器</el-checkbox>
            <div>
              <el-button size="small" @click="addTimeRange(rule)">添加无需遮蔽时间段</el-button>
              <div
                v-for="(range, rangeIndex) in rule.timeRanges"
                :key="rangeIndex"
                class="time-range"
              >
                <el-time-select
                  v-model="range.start"
                  start="00:00"
                  step="00:30"
                  end="23:30"
                  placeholder="开始"
                /><span>至</span
                ><el-time-select
                  v-model="range.end"
                  start="00:00"
                  step="00:30"
                  end="23:30"
                  placeholder="结束"
                /><el-button link type="danger" @click="rule.timeRanges.splice(rangeIndex, 1)"
                  >删除</el-button
                >
              </div>
            </div>
          </div></el-collapse-item
        ></el-collapse
      >
      <div class="binding-heading">
        <div>
          <h3>包绑定</h3>
          <p class="muted">每个组织或用户只能绑定一个 ABAC 权限包。</p>
        </div>
      </div>
      <el-tabs class="binding-tabs"
        ><el-tab-pane label="组织"
          ><el-input
            v-model="bindingKeyword"
            clearable
            placeholder="搜索组织名称"
            :prefix-icon="Search"
          /><el-table
            ref="organizationBindingTable"
            height="320"
            :data="filteredBindingOrganizations"
            class="picker-table"
            @selection-change="updateOrganizationBindingSelection"
            ><el-table-column
              type="selection"
              width="48"
              :selectable="canSelectOrganizationBinding"
            /><el-table-column prop="name" label="组织名称" /><el-table-column
              prop="orgType"
              label="类型"
              width="130"
            /><el-table-column label="绑定状态" width="200"
              ><template #default="{ row }"
                ><el-tag
                  v-if="bindingStatus('ORGANIZATION', row.id) === '当前权限包'"
                  type="success"
                  effect="plain"
                  >当前权限包</el-tag
                ><el-tag
                  v-else-if="bindingStatus('ORGANIZATION', row.id)"
                  type="info"
                  effect="plain"
                  >已绑定：{{ bindingStatus('ORGANIZATION', row.id) }}</el-tag
                ><span v-else class="muted">未绑定</span></template
              ></el-table-column
            ></el-table
          ></el-tab-pane
        ><el-tab-pane label="用户"
          ><el-input
            v-model="bindingKeyword"
            clearable
            placeholder="搜索姓名或账号"
            :prefix-icon="Search"
          /><el-table
            ref="userBindingTable"
            height="320"
            :data="filteredBindingUsers"
            class="picker-table"
            @selection-change="updateUserBindingSelection"
            ><el-table-column
              type="selection"
              width="48"
              :selectable="canSelectUserBinding"
            /><el-table-column label="姓名"
              ><template #default="{ row }">{{
                row.fullName || row.username
              }}</template></el-table-column
            ><el-table-column prop="username" label="账号" /><el-table-column
              label="绑定状态"
              width="200"
              ><template #default="{ row }"
                ><el-tag
                  v-if="bindingStatus('USER', row.id) === '当前权限包'"
                  type="success"
                  effect="plain"
                  >当前权限包</el-tag
                ><el-tag v-else-if="bindingStatus('USER', row.id)" type="info" effect="plain"
                  >已绑定：{{ bindingStatus('USER', row.id) }}</el-tag
                ><span v-else class="muted">未绑定</span></template
              ></el-table-column
            ></el-table
          ></el-tab-pane
        ></el-tabs
      ></el-form
    ><template #footer
      ><el-button @click="editingPackage = null">取消</el-button
      ><el-button type="primary" @click="savePackage">保存权限包</el-button></template
    ></el-dialog
  >
</template>

<style scoped>
.permission {
  padding: 18px;
}
.permission :deep(.el-alert) {
  margin-bottom: 16px;
}
.member-toolbar {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}
.member-filters {
  display: flex;
  gap: 10px;
}
.member-filters .el-input {
  width: 200px;
}
.member-filters .el-select {
  width: 180px;
}
.member-id {
  display: block;
  margin-top: 4px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.data-tag {
  margin: 2px 5px 2px 0;
}
.muted {
  color: var(--el-text-color-secondary);
}
.block-muted {
  display: block;
  margin: 0 0 12px;
}
.candidate-table {
  margin-top: 16px;
}
.role-description {
  margin-top: 18px;
}
.dialog-section + .dialog-section {
  margin-top: 26px;
}
.dialog-heading,
.sensitive-heading,
.binding-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.sensitive-heading .el-alert {
  flex: 1;
}
.binding-heading {
  margin-top: 22px;
}
.binding-heading h3,
.binding-heading p {
  margin: 0;
}
.binding-heading p {
  margin-top: 4px;
  font-size: 13px;
}
.binding-summary {
  display: flex;
  gap: 16px;
  margin: 0 0 12px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.rbac-layout {
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr);
  align-items: stretch;
  min-height: 420px;
}
.rbac-layout aside {
  min-height: 0;
  height: 100%;
  overflow-x: hidden;
  overflow-y: auto;
  padding-right: 16px;
  border-right: 1px solid var(--el-border-color);
}
.rbac-layout aside button {
  display: grid;
  width: 100%;
  padding: 10px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: inherit;
  text-align: left;
  cursor: pointer;
}
.rbac-layout aside button.active,
.rbac-layout aside button:hover {
  background: var(--el-fill-color-light);
}
.rbac-layout aside small {
  color: var(--el-text-color-secondary);
}
.rbac-layout main {
  min-width: 0;
  padding-left: 18px;
}
.action-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.action-row .el-divider {
  height: 18px;
  margin: 0 2px;
}
.two,
.rule {
  display: flex;
  gap: 10px;
  align-items: center;
  margin-bottom: 10px;
}
.two > .el-form-item,
.rule .el-input,
.rule .el-select {
  flex: 1;
}
.rule .el-select {
  min-width: 180px;
}
.rule .el-checkbox {
  white-space: nowrap;
}
.direction-rules {
  display: grid;
  gap: 12px;
  padding: 8px 12px;
}
.direction-rule {
  display: grid;
  grid-template-columns: 110px minmax(220px, 1fr);
  align-items: center;
  gap: 12px;
}
.condition-list {
  display: grid;
  gap: 12px;
  padding: 8px 12px;
}
.inherited-table-tag {
  margin-left: 8px;
}
.time-range {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 10px;
}
@media (max-width: 850px) {
  .member-toolbar,
  .member-filters,
  .sensitive-heading,
  .binding-heading {
    align-items: stretch;
    flex-direction: column;
  }
  .member-filters .el-input,
  .member-filters .el-select {
    width: 100%;
  }
  .rbac-layout {
    grid-template-columns: 1fr;
  }
  .rbac-layout aside {
    height: auto;
    border-right: 0;
    border-bottom: 1px solid var(--el-border-color);
    padding-bottom: 12px;
  }
  .rbac-layout main {
    padding: 16px 0;
  }
  .two,
  .rule,
  .time-range {
    flex-wrap: wrap;
  }
}
</style>
<style scoped>
.mask-select--partial :deep(.el-select__selected-item) {
  color: var(--el-color-warning);
}
.mask-select--full :deep(.el-select__selected-item) {
  color: var(--el-color-danger);
}
.sensitive-toolbar {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin: 0 0 16px;
}
.sensitive-heading > .el-button {
  display: none;
}
</style>
<style>
.mask-option--partial { color: var(--el-color-warning) !important; }
.mask-option--full { color: var(--el-color-danger) !important; }
</style>
