import { delay, http as mockHttp, HttpResponse } from 'msw'
import { auctions, leads, memberships, organizationTree, preowned, vehicles } from './fixtures'

const base = '*/api/v1'
const ok = (data, request) =>
  HttpResponse.json({
    code: 'SUCCESS',
    data,
    requestId: request.headers.get('X-Request-Id') || 'mock-request',
  })
const page = (items, url) => {
  const p = Number(url.searchParams.get('page') || 1)
  const s = Number(url.searchParams.get('pageSize') || 20)
  return { items: items.slice((p - 1) * s, p * s), total: items.length, page: p, pageSize: s }
}
const filterVehicles = (items, url) => {
  const key = (url.searchParams.get('keyword') || '').toLowerCase()
  const brand = url.searchParams.get('brand')
  const status = url.searchParams.get('status')
  return items.filter(
    (x) =>
      (!key || `${x.brand}${x.series}${x.model}`.toLowerCase().includes(key)) &&
      (!brand || x.brand === brand) &&
      (!status || x.status === status),
  )
}
const permissionModel = {
  actions: [
    { actionCode: 'READ', name: '读取', description: '读取资源', status: 'ACTIVE' },
    { actionCode: 'CREATE', name: '创建', description: '创建资源', status: 'ACTIVE' },
    { actionCode: 'UPDATE', name: '更新', description: '更新资源', status: 'ACTIVE' },
    { actionCode: 'PUBLISH', name: '发布', description: '发布资源', status: 'ACTIVE' },
    {
      actionCode: 'MOVE',
      name: '移动组织节点',
      description: '调整组织节点所属上级组织',
      status: 'ACTIVE',
    },
    {
      actionCode: 'FOLLOW',
      name: '跟进线索',
      description: '更新销售线索的跟进状态',
      status: 'ACTIVE',
    },
    { actionCode: 'SCHEDULE', name: '排期拍卖', description: '调整拍卖活动时间', status: 'ACTIVE' },
    {
      actionCode: 'CONFIRM',
      name: '确认拍卖结果',
      description: '确认拍卖成交或流拍结果',
      status: 'ACTIVE',
    },
  ],
  resources: [
    {
      resourceType: 'vehicle',
      name: '车辆',
      ownerService: 'cargo-vehicle-service',
      description: '新车资源',
      abacProtected: true,
      status: 'ACTIVE',
      actionCodes: ['READ', 'CREATE', 'UPDATE', 'PUBLISH'],
    },
    {
      resourceType: 'sales_lead',
      name: '销售线索',
      ownerService: 'cargo-lead-service',
      description: '销售线索',
      abacProtected: true,
      status: 'ACTIVE',
      actionCodes: ['READ', 'ASSIGN', 'FOLLOW'],
    },
  ],
  entities: [
    {
      id: 1,
      resourceType: 'vehicle',
      ownerService: 'cargo-vehicle-service',
      schemaName: 'cargo_vehicle',
      tableName: 'vehicle',
      primaryKeyField: 'id',
      tenantField: 'tenant_id',
      organizationField: 'organization_id',
      userFields: [],
      tenantVisible: true,
      status: 'ACTIVE',
      fields: [
        {
          id: 11,
          fieldName: 'listed_price',
          dataType: 'decimal',
          columnComment: '挂牌价',
          primaryKey: false,
          indexed: false,
          sensitive: false,
          defaultMaskStrategy: 'NONE',
          tenantVisible: true,
        },
        {
          id: 12,
          fieldName: 'cost_price',
          dataType: 'decimal',
          columnComment: '成本价',
          primaryKey: false,
          indexed: false,
          sensitive: true,
          defaultMaskStrategy: 'FULL_MASK',
          tenantVisible: true,
        },
      ],
    },
    {
      id: 2,
      resourceType: 'sales_lead',
      ownerService: 'cargo-lead-service',
      schemaName: 'cargo_lead',
      tableName: 'sales_lead',
      primaryKeyField: 'id',
      tenantField: 'tenant_id',
      organizationField: 'organization_id',
      userFields: ['assignee_user_id'],
      tenantVisible: true,
      status: 'ACTIVE',
      fields: [
        {
          id: 21,
          fieldName: 'phone',
          dataType: 'varchar',
          columnComment: '联系电话',
          primaryKey: false,
          indexed: false,
          sensitive: true,
          defaultMaskStrategy: 'PARTIAL_MASK',
          tenantVisible: true,
        },
      ],
    },
  ],
  entityRelations: [],
  abacCapabilities: {
    rowOptions: ['PARENT_ALL', 'PARENT_USER', 'SELF_ALL', 'SELF_USER', 'CHILD_ALL', 'CHILD_USER'],
    columnConditions: ['TRUSTED_NETWORK', 'TIME_RANGE', 'DEVICE_TYPE', 'BROWSER'],
  },
}
permissionModel.actions.push(
  { actionCode: 'DELETE', name: '删除', description: '删除资源', status: 'ACTIVE' },
  {
    actionCode: 'UNPUBLISH',
    name: '下架',
    description: '将已发布资源下架为草稿',
    status: 'ACTIVE',
  },
  { actionCode: 'ASSIGN', name: '分配', description: '分配业务负责人', status: 'ACTIVE' },
  { actionCode: 'BID', name: '出价', description: '参与实时竞拍', status: 'ACTIVE' },
)
const tenantRoles = [
  {
    id: 1,
    code: 'PLATFORM_SUPER_ADMIN',
    name: '平台超级管理员',
    description: '系统内置平台管理角色，不向租户展示',
    scopeType: 'PLATFORM',
    builtin: true,
    status: 'ACTIVE',
    version: 1,
  },
  {
    id: 2,
    code: 'TENANT_ADMIN_TEMPLATE',
    name: '租户管理员模板',
    description: '平台模板',
    scopeType: 'PLATFORM',
    builtin: true,
    status: 'ACTIVE',
    version: 1,
  },
  {
    id: 3,
    code: 'SALES_AGENT',
    name: '销售顾问',
    description: '租户自定义角色',
    scopeType: 'TENANT',
    builtin: false,
    status: 'ACTIVE',
    version: 1,
  },
]
const rolePairs = new Map([
  [1, [{ resourceType: 'vehicle', actionCode: 'READ' }]],
  [2, [{ resourceType: 'sales_lead', actionCode: 'READ' }]],
])
const roleBindings = [{ id: 1, userId: 1, organizationId: 11, roleId: 1, status: 'ACTIVE' }]
const abacPackages = [
  {
    id: 1,
    code: 'STORE_STANDARD',
    name: '门店标准包',
    description: '门店可见范围与敏感字段规则',
    status: 'ACTIVE',
    version: 1,
    rowRules: [
      {
        entityId: 1,
        parentMode: 'ALL',
        selfMode: 'ALL',
        childMode: 'NONE',
        ownershipField: null,
      },
    ],
    columnRules: [
      {
        fieldId: 12,
        maskStrategy: 'FULL_MASK',
        trustedNetworkOnly: false,
        timeStart: null,
        timeEnd: null,
        deviceTypes: [],
        browsers: [],
      },
    ],
    bindings: [{ subjectType: 'ORGANIZATION', subjectId: 11 }],
  },
]
const schemaSnapshots = [
  {
    snapshotId: 'snapshot-901',
    saved: true,
    createdAt: '2026-08-06T09:00:02',
    tables: [
      {
        tableName: 'vehicle',
        fields: [
          { fieldName: 'id', sensitivityLevel: 'NO_MASKING' },
          { fieldName: 'tenant_id', sensitivityLevel: 'NO_MASKING' },
          { fieldName: 'vin', sensitivityLevel: 'PARTIAL_MASKING' },
        ],
      },
    ],
  },
]
const pendingSchemaScans = new Map()

// POST /auth/* — UAT 可用；开发环境提供等形响应。
export const handlers = [
  mockHttp.post(`${base}/auth/login`, async ({ request }) => {
    const body = await request.json()
    if (body.password === 'wrongpass')
      return HttpResponse.json(
        { code: 'UNAUTHENTICATED', message: '账号或密码错误', requestId: 'mock-auth-denied' },
        { status: 401 },
      )
    return ok(
      {
        accessToken: 'mock-access-token',
        refreshToken: 'mock-refresh-token',
        expiresIn: 900,
        user: {
          id: 1,
          username: body.account,
          tenantId: 1,
          tenantIds: [1, 2],
          tenants: [
            { tenantId: 1, tenantName: '平台总览', tenantType: 'PLATFORM_OVERVIEW' },
            { tenantId: 2, tenantName: '示例租户', tenantType: 'NORMAL' },
          ],
          status: 'ACTIVE',
          platformSuperAdmin: body.account === 'admin',
          tenantSuperAdmin: true,
        },
      },
      request,
    )
  }),
  mockHttp.post(`${base}/auth/switch-tenant`, async ({ request }) => {
    const body = await request.json()
    return ok(
      {
        accessToken: 'mock-access-token',
        refreshToken: 'mock-refresh-token',
        expiresIn: 900,
        user: {
          id: 1,
          username: 'admin',
          tenantId: body.tenantId,
          tenantIds: [1, 2],
          tenants: [
            { tenantId: 1, tenantName: '平台总览', tenantType: 'PLATFORM_OVERVIEW' },
            { tenantId: 2, tenantName: '示例租户', tenantType: 'NORMAL' },
          ],
          status: 'ACTIVE',
          platformSuperAdmin: true,
          tenantSuperAdmin: true,
        },
      },
      request,
    )
  }),
  mockHttp.post(`${base}/auth/refresh`, ({ request }) =>
    ok(
      {
        accessToken: 'mock-access-token-refreshed',
        refreshToken: 'mock-refresh-token-rotated',
        expiresIn: 900,
        user: {
          id: 1,
          username: 'admin',
          tenantId: 1,
          status: 'ACTIVE',
          platformSuperAdmin: true,
          tenantSuperAdmin: true,
        },
      },
      request,
    ),
  ),
  // GET/POST /vehicles — 源码可用，UAT 网关未部署。
  mockHttp.get(`${base}/vehicles`, ({ request }) => {
    const url = new URL(request.url)
    return ok(page(filterVehicles(vehicles, url), url), request)
  }),
  mockHttp.get(`${base}/vehicles/:id`, ({ params, request }) => {
    const found = vehicles.find((x) => String(x.id) === params.id)
    return found
      ? ok(found, request)
      : HttpResponse.json({ code: 'NOT_FOUND', message: '车辆不存在' }, { status: 404 })
  }),
  mockHttp.post(`${base}/vehicles`, async ({ request }) => {
    const body = await request.json()
    const row = { ...body, id: Date.now(), status: 'DRAFT', version: 1 }
    vehicles.unshift(row)
    return ok(row, request)
  }),
  mockHttp.patch(`${base}/vehicles/:id`, async ({ params, request }) => {
    const row = vehicles.find((x) => String(x.id) === params.id)
    Object.assign(row, await request.json(), { version: row.version + 1 })
    return ok(row, request)
  }),
  mockHttp.post(`${base}/vehicles/:id/publish`, async ({ params, request }) => {
    const row = vehicles.find((item) => String(item.id) === params.id)
    row.status = 'PUBLISHED'
    row.version++
    return ok(row, request)
  }),
  mockHttp.post(`${base}/vehicles/:id/unpublish`, async ({ params, request }) => {
    const row = vehicles.find((item) => String(item.id) === params.id)
    row.status = 'DRAFT'
    row.version++
    return ok(row, request)
  }),
  mockHttp.delete(`${base}/vehicles/:id`, ({ params, request }) => {
    const index = vehicles.findIndex((item) => String(item.id) === params.id)
    if (index >= 0) vehicles.splice(index, 1)
    return ok(null, request)
  }),
  // /pre-owned-vehicles — 源码可用，UAT 网关未部署。
  mockHttp.get(`${base}/pre-owned-vehicles`, ({ request }) => {
    const url = new URL(request.url)
    return ok(page(filterVehicles(preowned, url), url), request)
  }),
  mockHttp.get(`${base}/pre-owned-vehicles/:id`, ({ params, request }) => {
    const found = preowned.find((x) => String(x.id) === params.id)
    return found
      ? ok(found, request)
      : HttpResponse.json({ code: 'NOT_FOUND', message: '车源不存在' }, { status: 404 })
  }),
  mockHttp.post(`${base}/pre-owned-vehicles`, async ({ request }) => {
    const row = { ...(await request.json()), id: Date.now(), status: 'DRAFT', version: 1 }
    preowned.unshift(row)
    return ok(row, request)
  }),
  mockHttp.patch(`${base}/pre-owned-vehicles/:id`, async ({ params, request }) => {
    const row = preowned.find((x) => String(x.id) === params.id)
    Object.assign(row, await request.json(), { version: row.version + 1 })
    return ok(row, request)
  }),
  mockHttp.put(`${base}/pre-owned-vehicles/:id/inspection-report`, async ({ params, request }) => {
    const row = preowned.find((x) => String(x.id) === params.id)
    row.inspectionReport = (await request.json()).report
    row.version++
    return ok(row, request)
  }),
  mockHttp.post(`${base}/pre-owned-vehicles/:id/publish`, async ({ params, request }) => {
    const row = preowned.find((item) => String(item.id) === params.id)
    row.status = 'PUBLISHED'
    row.version++
    return ok(row, request)
  }),
  mockHttp.post(`${base}/pre-owned-vehicles/:id/unpublish`, async ({ params, request }) => {
    const row = preowned.find((item) => String(item.id) === params.id)
    row.status = 'DRAFT'
    row.version++
    return ok(row, request)
  }),
  mockHttp.delete(`${base}/pre-owned-vehicles/:id`, ({ params, request }) => {
    const index = preowned.findIndex((item) => String(item.id) === params.id)
    if (index >= 0) preowned.splice(index, 1)
    return ok(null, request)
  }),
  // /leads — 源码可用，UAT 网关未部署。
  mockHttp.post(`${base}/leads`, async ({ request }) =>
    ok(
      { id: Date.now(), leadNo: `L${Date.now()}`, ...(await request.json()), status: 'NEW' },
      request,
    ),
  ),
  mockHttp.get(`${base}/leads`, ({ request }) => {
    const url = new URL(request.url)
    const status = url.searchParams.get('status')
    return ok(
      page(
        leads.filter((x) => !status || x.status === status),
        url,
      ),
      request,
    )
  }),
  mockHttp.patch(`${base}/leads/:id`, async ({ params, request }) => {
    const row = leads.find((x) => String(x.id) === params.id)
    Object.assign(row, await request.json(), { version: row.version + 1 })
    return ok(row, request)
  }),
  // /auctions — 源码可用，UAT 网关未部署。
  mockHttp.get(`${base}/auctions`, ({ request }) => {
    const url = new URL(request.url)
    const status = url.searchParams.get('status')
    const ended = new Set(['SETTLING', 'SUCCESS', 'FAILED', 'CANCELLED', 'COMPLETED', 'CLOSED'])
    return ok(
      page(
        auctions.filter(
          (x) => !status || (status === 'ENDED' ? ended.has(x.status) : x.status === status),
        ),
        url,
      ),
      request,
    )
  }),
  mockHttp.get(`${base}/auctions/:id`, ({ params, request }) => {
    const row = auctions.find((x) => String(x.id) === params.id)
    return row
      ? ok(row, request)
      : HttpResponse.json({ code: 'NOT_FOUND', message: '拍卖不存在' }, { status: 404 })
  }),
  mockHttp.post(`${base}/auctions`, async ({ request }) => {
    const row = {
      ...(await request.json()),
      id: Date.now(),
      auctionNo: `A${Date.now()}`,
      status: 'DRAFT',
      bidVersion: 0,
      version: 1,
    }
    auctions.unshift(row)
    return ok(row, request)
  }),
  mockHttp.patch(`${base}/auctions/:id`, async ({ params, request }) => {
    const row = auctions.find((item) => String(item.id) === params.id)
    Object.assign(row, await request.json(), { version: row.version + 1 })
    return ok(row, request)
  }),
  mockHttp.post(`${base}/auctions/:id/publish`, async ({ params, request }) => {
    const row = auctions.find((item) => String(item.id) === params.id)
    row.status = 'SCHEDULED'
    row.version++
    return ok(row, request)
  }),
  mockHttp.post(`${base}/auctions/:id/confirm-result`, async ({ params, request }) => {
    const row = auctions.find((item) => String(item.id) === params.id)
    const body = await request.json()
    row.status = body.confirmed ? 'COMPLETED' : 'CLOSED'
    row.version++
    return ok(row, request)
  }),
  mockHttp.post(`${base}/auctions/:id/bids`, async ({ params, request }) => {
    await delay(450)
    const key = request.headers.get('Idempotency-Key')
    if (!key)
      return HttpResponse.json(
        { code: 'IDEMPOTENCY_KEY_REQUIRED', message: '缺少幂等键' },
        { status: 422 },
      )
    const row = auctions.find((x) => String(x.id) === params.id)
    const body = await request.json()
    if (Number(body.amount) < Number(row.currentPrice) + Number(row.minIncrement))
      return HttpResponse.json(
        { code: 'BID_TOO_LOW', message: '报价低于最小有效价格', requestId: 'mock-bid-low' },
        { status: 422 },
      )
    row.currentPrice = body.amount
    row.bidVersion++
    return ok(
      {
        bidNo: `B${Date.now()}`,
        auctionId: row.id,
        amount: row.currentPrice,
        version: row.bidVersion,
        endAt: row.endAt,
        leading: true,
        extended: false,
      },
      request,
    )
  }),
  // 组织/成员 — 源码可用，UAT 网关未部署。
  mockHttp.get(`${base}/organizations/tree`, ({ request }) => ok(organizationTree, request)),
  mockHttp.get(`${base}/organizations/my-contexts`, ({ request }) =>
    ok(
      [
        { id: 10, name: '华南汽车集团', orgType: 'CLUSTER' },
        { id: 11, name: '天河旗舰店', orgType: 'STORE' },
      ],
      request,
    ),
  ),
  mockHttp.get(`${base}/organizations/:id/memberships`, ({ request }) =>
    ok(page(memberships, new URL(request.url)), request),
  ),
  mockHttp.post(`${base}/organizations/:id/memberships`, async ({ request }) => {
    const body = await request.json()
    const row = {
      id: Date.now(),
      userId: body.userId,
      username: `user.${body.userId}`,
      roles: [{ id: 2, name: '销售顾问' }],
      status: 'ACTIVE',
      version: 1,
    }
    memberships.push(row)
    return ok(row, request)
  }),
  mockHttp.patch(`${base}/memberships/:id/status`, async ({ params, request }) => {
    const row = memberships.find((x) => String(x.id) === params.id)
    Object.assign(row, await request.json(), { version: row.version + 1 })
    return ok(row, request)
  }),
  // POST /platform/tenants — 源码可用，UAT 网关未部署。
  mockHttp.post(`${base}/platform/tenants`, async ({ request }) => {
    const body = await request.json()
    if (body.tenantCode === 'exists')
      return HttpResponse.json(
        { code: 'TENANT_CODE_EXISTS', message: '租户编码已存在', requestId: 'mock-tenant-exists' },
        { status: 409 },
      )
    const tenantId = Date.now()
    return ok(
      {
        tenantId,
        tenantCode: body.tenantCode,
        tenantName: body.tenantName,
        status: 'ACTIVE',
        rootOrganizationId: tenantId + 1,
        adminUserId: tenantId + 2,
        adminUsername: body.adminUsername,
        tenantAdminRoleId: tenantId + 3,
      },
      request,
    )
  }),
  mockHttp.get(`${base}/platform/tenants`, ({ request }) =>
    ok(
      [
        {
          id: 1,
          tenantCode: 'platform-overview',
          name: '平台总览',
          tenantType: 'PLATFORM_OVERVIEW',
          status: 'ACTIVE',
        },
      ],
      request,
    ),
  ),
  mockHttp.post(`${base}/platform/users`, async ({ request }) => {
    const body = await request.json()
    return ok({ userId: Date.now(), tenantId: body.tenantId, username: body.username }, request)
  }),
  // 权限模块重构：资源、动作、绑定及 ABAC 包均以新版结构化契约提供。
  mockHttp.get(`${base}/roles`, ({ request }) =>
    ok(
      tenantRoles.filter((role) => role.code !== 'PLATFORM_SUPER_ADMIN'),
      request,
    ),
  ),
  mockHttp.post(`${base}/roles`, async ({ request }) => {
    const body = await request.json()
    const row = { id: Date.now(), ...body, builtin: false, status: 'ACTIVE', version: 1 }
    tenantRoles.push(row)
    return ok(row, request)
  }),
  mockHttp.get(`${base}/permissions/catalog`, ({ request }) => ok(permissionModel, request)),
  mockHttp.get(`${base}/permissions/roles/:id`, ({ params, request }) =>
    ok(rolePairs.get(Number(params.id)) || [], request),
  ),
  mockHttp.put(`${base}/permissions/roles/:id`, async ({ params, request }) => {
    rolePairs.set(Number(params.id), await request.json())
    return ok(null, request)
  }),
  mockHttp.get(`${base}/role-bindings`, ({ request }) => ok(roleBindings, request)),
  mockHttp.post(`${base}/role-bindings`, async ({ request }) => {
    const row = { id: Date.now(), ...(await request.json()), status: 'ACTIVE' }
    roleBindings.push(row)
    return ok(row, request)
  }),
  mockHttp.delete(`${base}/role-bindings/:id`, ({ params, request }) => {
    const index = roleBindings.findIndex((item) => String(item.id) === params.id)
    if (index >= 0) roleBindings.splice(index, 1)
    return ok(null, request)
  }),
  mockHttp.get(`${base}/abac/packages`, ({ request }) => ok(abacPackages, request)),
  mockHttp.get(`${base}/abac/packages/schema-snapshots`, ({ request }) =>
    ok(
      schemaSnapshots.map(({ tables, ...item }) => ({
        ...item,
        tableCount: tables.length,
        fieldCount: tables.reduce((total, table) => total + table.fields.length, 0),
      })),
      request,
    ),
  ),
  mockHttp.get(`${base}/abac/packages/schema-snapshots/:id`, ({ params, request }) => {
    const snapshot = schemaSnapshots.find((item) => item.snapshotId === params.id)
    return snapshot
      ? ok(snapshot, request)
      : HttpResponse.json(
          { code: 'SCHEMA_SNAPSHOT_NOT_FOUND', message: '快照不存在' },
          { status: 404 },
        )
  }),
  mockHttp.get(`${base}/abac/packages/sensitive-fields`, ({ request }) =>
    ok(
      {
        id: null,
        version: 0,
        sourceSnapshotId: schemaSnapshots[0]?.snapshotId || '',
        entities: permissionModel.entities
          .filter((entity) => entity.columnRuleVisible)
          .map((entity) => ({
            entityId: entity.id,
            resourceType: entity.resourceType,
            tableName: entity.tableName,
            fields: (entity.fields || []).map((field) => ({
              id: field.id,
              fieldName: field.fieldName,
              maskStrategy: field.defaultMaskStrategy,
            })),
          })),
      },
      request,
    ),
  ),
  mockHttp.post(`${base}/abac/packages`, async ({ request }) => {
    const body = await request.json()
    const index = abacPackages.findIndex((item) => item.id === body.id)
    const row = { ...body, id: body.id || Date.now(), version: (body.version || 0) + 1 }
    if (index >= 0) abacPackages.splice(index, 1, row)
    else abacPackages.push(row)
    return ok(row, request)
  }),
  mockHttp.delete(`${base}/abac/packages/:id`, ({ params, request }) => {
    const index = abacPackages.findIndex((item) => String(item.id) === params.id)
    if (index >= 0) abacPackages.splice(index, 1)
    return ok(null, request)
  }),
  mockHttp.get(`${base}/audits`, ({ request }) =>
    ok(
      {
        items: [
          {
            occurredAt: '2026-08-06 10:42',
            actorName: 'admin',
            action: 'permission:save',
            resource: 'role:1',
            result: 'SUCCESS',
          },
        ],
        total: 1,
        page: 1,
        pageSize: 20,
      },
      request,
    ),
  ),
  mockHttp.get(`${base}/modeler/platform-roles`, ({ request }) =>
    ok(
      tenantRoles.filter((role) => role.scopeType === 'PLATFORM'),
      request,
    ),
  ),
  mockHttp.post(`${base}/modeler/platform-roles`, async ({ request }) => {
    const body = await request.json()
    const row = {
      id: Date.now(),
      ...body,
      scopeType: 'PLATFORM',
      builtin: true,
      status: 'ACTIVE',
      version: 0,
    }
    tenantRoles.push(row)
    return ok(row, request)
  }),
  mockHttp.put(`${base}/modeler/platform-roles/:id`, async ({ params, request }) => {
    const row = tenantRoles.find(
      (role) => String(role.id) === params.id && role.scopeType === 'PLATFORM',
    )
    if (!row)
      return HttpResponse.json(
        { code: 'PLATFORM_ROLE_NOT_FOUND', message: '平台角色模板不存在' },
        { status: 404 },
      )
    const body = await request.json()
    if (row.version !== body.version)
      return HttpResponse.json(
        { code: 'VERSION_CONFLICT', message: '平台角色模板已被修改，请刷新后重试' },
        { status: 409 },
      )
    Object.assign(row, {
      name: body.name,
      description: body.description,
      status: body.status,
      version: row.version + 1,
    })
    return ok(row, request)
  }),
  mockHttp.get(`${base}/modeler/catalog`, ({ request }) => ok(permissionModel, request)),
  mockHttp.put(`${base}/modeler/catalog`, async ({ request }) => {
    Object.assign(permissionModel, await request.json())
    return ok(permissionModel, request)
  }),
  mockHttp.get(`${base}/modeler/schema-scans`, ({ request }) =>
    ok(
      schemaSnapshots.map(({ tables, ...item }) => ({
        ...item,
        tableCount: tables.length,
        fieldCount: tables.reduce((total, table) => total + table.fields.length, 0),
      })),
      request,
    ),
  ),
  mockHttp.get(`${base}/modeler/schema-scans/:id`, ({ params, request }) => {
    const found =
      pendingSchemaScans.get(params.id) ||
      schemaSnapshots.find((item) => item.snapshotId === params.id)
    return found
      ? ok(found, request)
      : HttpResponse.json(
          { code: 'SCHEMA_SCAN_NOT_FOUND', message: '扫描结果不存在或已失效，请重新扫描' },
          { status: 404 },
        )
  }),
  mockHttp.post(`${base}/modeler/schema-scans`, ({ request }) => {
    const snapshotId = `scan-${Date.now()}`
    const row = {
      snapshotId,
      saved: false,
      tables: [
        {
          tableName: 'vehicle',
          fields: [
            { fieldName: 'id', sensitivityLevel: 'NO_MASKING' },
            { fieldName: 'tenant_id', sensitivityLevel: 'NO_MASKING' },
            { fieldName: 'vin', sensitivityLevel: 'NO_MASKING' },
          ],
        },
      ],
    }
    pendingSchemaScans.set(snapshotId, row)
    return ok(row, request)
  }),
  mockHttp.post(`${base}/modeler/schema-scans/:id/confirm`, async ({ params, request }) => {
    const row = pendingSchemaScans.get(params.id)
    if (!row)
      return HttpResponse.json(
        { code: 'SCHEMA_SCAN_NOT_FOUND', message: '扫描结果不存在或已失效，请重新扫描' },
        { status: 404 },
      )
    const body = await request.json()
    body.tables.forEach((table) => {
      let entity = permissionModel.entities.find((item) => item.tableName === table.tableName)
      if (!entity && (table.rowRuleVisible || table.columnRuleVisible)) {
        entity = {
          id: Date.now() + permissionModel.entities.length,
          resourceType: table.tableName,
          ownerService: 'database',
          schemaName: 'cargo_permission',
          tableName: table.tableName,
          primaryKeyField: table.fields.some((field) => field.fieldName === 'id')
            ? 'id'
            : table.fields[0]?.fieldName,
          tenantField: table.fields.some((field) => field.fieldName === 'tenant_id')
            ? 'tenant_id'
            : table.fields[0]?.fieldName,
          organizationField: table.fields.some((field) => field.fieldName === 'organization_id')
            ? 'organization_id'
            : null,
          userFields: table.fields
            .filter(
              (field) => field.fieldName === 'user_id' || field.fieldName.endsWith('_user_id'),
            )
            .map((field) => field.fieldName),
          status: 'ACTIVE',
          fields: table.fields.map((field, index) => ({
            id: Date.now() + index,
            fieldName: field.fieldName,
            dataType: 'UNKNOWN',
            columnComment: '',
            primaryKey: field.fieldName === 'id',
            indexed: field.fieldName === 'id',
            sensitive: field.sensitivityLevel !== 'NO_MASKING',
            defaultMaskStrategy:
              field.sensitivityLevel === 'FULL_MASKING'
                ? 'FULL_MASK'
                : field.sensitivityLevel === 'PARTIAL_MASKING'
                  ? 'PARTIAL_MASK'
                  : 'NONE',
            tenantVisible: true,
          })),
        }
        permissionModel.entities.push(entity)
      }
      if (entity) {
        entity.rowRuleVisible = Boolean(table.rowRuleVisible)
        entity.columnRuleVisible = Boolean(table.columnRuleVisible)
      }
    })
    const saved = {
      snapshotId: row.snapshotId,
      saved: true,
      createdAt: new Date().toISOString(),
      tables: body.tables,
    }
    pendingSchemaScans.delete(params.id)
    schemaSnapshots.unshift(saved)
    return ok(saved, request)
  }),
]

export const handlerGroups = Object.freeze({
  auth: handlers.slice(0, 3),
  vehicle: handlers.slice(3, 14),
  lead: handlers.slice(14, 17),
  auction: handlers.slice(17, 24),
  organization: handlers.slice(24, 29),
  permission: handlers.slice(29, 44),
  modeler: handlers.slice(44),
})
