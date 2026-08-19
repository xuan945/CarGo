import { customerHttp, http, unwrap } from './http'
import axios from 'axios'
import { runtimeConfig } from '@/config/runtime'
import { uuid } from '@/utils/format'

const query = (url, params, config) => http.get(url, { ...config, params }).then(unwrap)
const post = (url, data, config) => http.post(url, data, config).then(unwrap)
const patch = (url, data) => http.patch(url, data).then(unwrap)
const del = (url, config) => http.delete(url, config).then(unwrap)
const put = (url, data) => http.put(url, data).then(unwrap)
const customerPost = (url, data, config) => customerHttp.post(url, data, config).then(unwrap)
const customerQuery = (url, params) => customerHttp.get(url, { params }).then(unwrap)
const publicHttp = axios.create({ baseURL: runtimeConfig.apiBaseUrl, timeout: 36000 })
publicHttp.interceptors.request.use((config) => {
  config.headers['X-Request-Id'] ||= uuid()
  return config
})
const publicQuery = (url, params) => publicHttp.get(url, { params }).then(unwrap)

export const portalVehicleApi = {
  list: (params) => publicQuery('/vehicles', params),
  detail: (id) => publicQuery(`/vehicles/${id}`),
}

export const portalPreOwnedApi = {
  list: (params) => publicQuery('/pre-owned-vehicles', params),
  detail: (id) => publicQuery(`/pre-owned-vehicles/${id}`),
}

export const vehicleApi = {
  list: (params) => query('/vehicles', params),
  detail: (id) => query(`/vehicles/${id}`),
  create: (data) => post('/vehicles', data),
  update: (id, data) => patch(`/vehicles/${id}`, data),
  publish: (id, version) => post(`/vehicles/${id}/publish`, { version }),
  unpublish: (id, version) => post(`/vehicles/${id}/unpublish`, { version }),
  remove: (id, version) => http.delete(`/vehicles/${id}`, { data: { version } }).then(unwrap),
}
export const preOwnedApi = {
  list: (params) => query('/pre-owned-vehicles', params),
  detail: (id) => query(`/pre-owned-vehicles/${id}`),
  create: (data) => post('/pre-owned-vehicles', data),
  update: (id, data) => patch(`/pre-owned-vehicles/${id}`, data),
  updateReport: (id, report, version) =>
    http.put(`/pre-owned-vehicles/${id}/inspection-report`, { report, version }).then(unwrap),
  publish: (id, version) => post(`/pre-owned-vehicles/${id}/publish`, { version }),
  unpublish: (id, version) => post(`/pre-owned-vehicles/${id}/unpublish`, { version }),
  remove: (id, version) => http.delete(`/pre-owned-vehicles/${id}`, { data: { version } }).then(unwrap),
}
export const leadApi = {
  create: (data) => customerPost('/leads', data),
  list: (params) => query('/leads', params),
  detail: (id) => query(`/leads/${id}`),
  assign: (id, data) => patch(`/leads/${id}/assignee`, data),
  follow: (id, data) => patch(`/leads/${id}`, data),
}
export const auctionApi = {
  list: (params) => query('/auctions', params),
  detail: (id) => query(`/auctions/${id}`),
  create: (data) => post('/auctions', data),
  update: (id, data) => patch(`/auctions/${id}`, data),
  publish: (id, version) => post(`/auctions/${id}/publish`, { version }),
  unpublish: (id, version) => post(`/auctions/${id}/unpublish`, { version }),
  remove: (id) => del(`/auctions/${id}`),
  bids: (id, params) => query(`/auctions/${id}/bids`, params),
  confirm: (id, data) => post(`/auctions/${id}/confirm-result`, data),
  bid: (id, data, key) => customerPost(`/auctions/${id}/bids`, data, { headers: { 'Idempotency-Key': key } }),
}
export const customerAuthApi = {
  register: (data) => customerPost('/customer-auth/register', data),
  login: (data) => customerPost('/customer-auth/login', data),
}
export const flashSaleApi = {
  list: () => customerQuery('/flash-sales'),
  detail: (id) => customerQuery(`/flash-sales/${id}`),
  reserve: (id, key) => customerPost(`/flash-sales/${id}/orders`, {}, { headers: { 'Idempotency-Key': key } }),
  managedList: (organizationId) => query('/flash-sales/management', { organizationId }, { timeout: 8000 }),
  managedDetail: (id) => query(`/flash-sales/management/${id}`, undefined, { timeout: 8000 }),
  create: (data) => post('/flash-sales', data, { timeout: 8000 }),
  update: (id, data) => http.patch(`/flash-sales/${id}`, data, { timeout: 8000 }).then(unwrap),
  publish: (id, version) => post(`/flash-sales/${id}/publish`, { version }, { timeout: 8000 }),
  unpublish: (id, version) => post(`/flash-sales/${id}/unpublish`, { version }, { timeout: 8000 }),
  remove: (id) => del(`/flash-sales/${id}`, { timeout: 8000 }),
  orders: (id, params) => query(`/flash-sales/${id}/orders`, params, { timeout: 8000 }),
}
export const organizationApi = {
  provisionTenant: (data) => post('/platform/tenants', data),
  tenants: () => query('/platform/tenants'),
  createTenantUser: (data) => post('/platform/users', data),
  searchPlatformUsers: (keyword) => query('/platform/users', { keyword }),
  tree: () => query('/organizations/tree'),
  myContexts: () => query('/organizations/my-contexts'),
  tenantUsers: (keyword) => query('/organizations/users', keyword ? { keyword } : undefined),
  leadAssigneeCandidates: (organizationId) => query(`/organizations/${organizationId}/lead-assignee-candidates`),
  searchAllUsers: (keyword) => query('/organizations/users/search', { keyword }),
  addUserToCurrentTenant: (userId) => post(`/organizations/users/${userId}/tenant-membership`),
  memberships: (id, params) => query(`/organizations/${id}/memberships`, params),
  create: (data) => post('/organizations', data),
  update: (id, data) => patch(`/organizations/${id}`, data),
  move: (id, data) => patch(`/organizations/${id}/parent`, data),
  remove: (id, version) => http.delete(`/organizations/${id}`, { params: { version } }).then(unwrap),
  addMember: (id, data) => post(`/organizations/${id}/memberships`, data),
  addMembers: (id, userIds) => post(`/organizations/${id}/memberships/batch`, { userIds }),
  updateMemberRoles: (id, data) => http.put(`/memberships/${id}/roles`, data).then(unwrap),
  updateMemberStatus: (id, data) => patch(`/memberships/${id}/status`, data),
  removeMembership: (id) => http.delete(`/memberships/${id}`).then(unwrap),
}
export const permissionApi = {
  checkCurrent: (permissionCode, organizationId) => post('/permissions/me/check', { permissionCode, organizationId }),
  leadAssigneePermissions: (organizationId, userIds) => post('/permissions/lead-assignees', { organizationId, userIds }),
  roles: () => query('/roles'),
  catalog: () => query('/permissions/catalog'),
  createRole: (data) => post('/roles', data),
  updateRole: (id, data) => patch(`/roles/${id}`, data),
  deleteRole: (id, version) => http.delete(`/roles/${id}`, { params: { version } }).then(unwrap),
  rolePermissions: (roleId) => query(`/permissions/roles/${roleId}`),
  saveRolePermissions: (roleId, pairs) => put(`/permissions/roles/${roleId}`, pairs),
  bindings: () => query('/role-bindings'),
  myRoleBindings: () => query('/role-bindings/me'),
  createBinding: (data) => post('/role-bindings', data),
  deleteBinding: (id) => http.delete(`/role-bindings/${id}`).then(unwrap),
  abacPackages: () => query('/abac/packages'),
  abacSchemaSnapshots: () => query('/abac/packages/schema-snapshots'),
  abacSchemaSnapshot: (snapshotId) => query(`/abac/packages/schema-snapshots/${snapshotId}`),
  sensitiveFields: () => query('/abac/packages/sensitive-fields'),
  pullSensitiveFields: () => post('/abac/packages/sensitive-fields/pull'),
  saveSensitiveFields: (data) => put('/abac/packages/sensitive-fields', data),
  saveAbacPackage: (data) => post('/abac/packages', data),
  deleteAbacPackage: (id) => http.delete(`/abac/packages/${id}`).then(unwrap),
  audits: (params) => query('/audits', params),
}
export const modelerApi = {
  platformRoles: () => query('/modeler/platform-roles'),
  createPlatformRole: (data) => post('/modeler/platform-roles', data),
  updatePlatformRole: (id, data) => put(`/modeler/platform-roles/${id}`, data),
  catalog: () => query('/modeler/catalog'),
  saveCatalog: (data) => put('/modeler/catalog', data),
  schemaSnapshots: (params) => query('/modeler/schema-scans', params),
  // 元数据扫描会同步遍历 information_schema，不能沿用普通请求的 12 秒超时。
  startSchemaScan: () => post('/modeler/schema-scans', {}, { timeout: 360000 }),
  confirmSchemaScan: (snapshotId, data) => post(`/modeler/schema-scans/${snapshotId}/confirm`, data),
  schemaScan: (snapshotId) => query(`/modeler/schema-scans/${snapshotId}`),
}

export const agentApi = {
  chat: (data) => post('/agent/chat', data, { timeout: 30000 }),
  run: (runId) => query(`/agent/runs/${runId}`),
  resume: (runId, data) => post(`/agent/runs/${runId}/resume`, data),
  cancel: (runId) => post(`/agent/runs/${runId}/cancel`),
  sessions: () => query('/agent/sessions'),
  messages: (sessionId) => query(`/agent/sessions/${sessionId}/messages`),
  agents: () => query('/agent/config/agents'),
  saveAgent: (code, data) => put(`/agent/config/agents/${code}`, data),
  llms: () => query('/agent/config/llms'),
  saveLlm: (code, data) => put(`/agent/config/llms/${code}`, data),
  skills: () => query('/agent/config/skills'),
  saveSkill: (code, data) => put(`/agent/config/skills/${code}`, data),
  safetyRules: () => query('/agent/config/safety-rules'),
  saveSafetyRule: (code, data) => put(`/agent/config/safety-rules/${code}`, data),
  documents: () => query('/agent/knowledge'),
  uploadDocument: (file) => {
    const data = new FormData()
    data.append('upload', file)
    return http.post('/agent/knowledge', data, {
      timeout: 360000,
      headers: { 'Content-Type': 'multipart/form-data' },
    }).then(unwrap)
  },
}
