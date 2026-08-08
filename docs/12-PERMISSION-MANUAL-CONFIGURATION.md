# 业务建模器与权限中心手动配置指南

本文用于在数据库表结构已经完成、但没有任何默认业务模型数据的环境中，从零配置业务建模器、RBAC 和 ABAC。

系统不会自动创建平台角色模板、动作、资源、ABAC 实体、字段、权限包或角色策略。平台超级管理员账号不属于业务模型初始化数据，不受本指南清理和配置过程影响。

## 1. 配置入口与身份边界

- 权限服务默认地址：`http://172.26.99.163:8103`
- 平台建模器接口：`/api/v1/modeler/**`
- 租户角色接口：`/api/v1/roles/**`
- 租户 RBAC 接口：`/api/v1/permissions/**`
- 租户角色绑定接口：`/api/v1/role-bindings/**`
- 租户 ABAC 接口：`/api/v1/abac/packages/**`
- 所有管理接口均使用 `Authorization: Bearer <accessToken>`
- 只有平台超级管理员可以配置业务模型和读取平台角色模板
- 租户超级管理员只能配置自己租户的角色、策略、角色绑定和 ABAC 权限包

推荐严格按照以下顺序配置：

1. 登记并扫描数据库元数据源
2. 配置独立动作
3. 配置资源
5. 从扫描结果选择 ABAC 实体和字段
6. 整体保存平台业务模型
7. 创建租户角色
8. 配置角色 RBAC 权限
9. 绑定用户、组织和角色
10. 创建 ABAC 权限包及绑定

## 2. 数据库元数据扫描

扫描只读取 `information_schema`，不会读取业务表数据。

### 2.1 执行扫描

```http
POST /api/v1/modeler/schema-scans
Authorization: Bearer <平台超级管理员 accessToken>
Content-Type: application/json

```

扫描接口不需要请求体，只扫描当前权限服务连接的数据库。返回的 `scanId` 仅临时保存在服务内存中；使用 `GET /api/v1/modeler/schema-scans/{scanId}` 可重新读取。

### 2.2 确认字段快照

```http
POST /api/v1/modeler/schema-scans/{scanId}/confirm
Authorization: Bearer <平台超级管理员 accessToken>
Content-Type: application/json

{
  "tables": [
    {"tableName":"vehicle","fields":[{"fieldName":"vin","sensitivityLevel":"FULL_MASKING"}]}
  ]
}
```

敏感级别仅允许 `NO_MASKING`（无需遮蔽）、`PARTIAL_MASKING`（部分遮蔽）和 `FULL_MASKING`（全部遮蔽）。确认后，后端才将全部表字段逐行写入 `permission_schema_scan`。

## 3. 配置平台业务模型

先调用 `GET /api/v1/modeler/catalog` 获取当前模型。首次配置时四个数组均为空。

使用下面的整体替换接口保存：

```http
PUT /api/v1/modeler/catalog
Authorization: Bearer <平台超级管理员 accessToken>
Content-Type: application/json
```

示例请求：

```json
{
  "actions": [
    {"actionCode": "READ", "name": "读取", "description": "读取资源", "status": "ACTIVE"},
    {"actionCode": "CREATE", "name": "创建", "description": "创建资源", "status": "ACTIVE"},
    {"actionCode": "UPDATE", "name": "更新", "description": "更新资源", "status": "ACTIVE"},
    {"actionCode": "DELETE", "name": "删除", "description": "删除资源", "status": "ACTIVE"}
  ],
  "resources": [
    {
      "resourceType": "vehicle",
      "name": "车辆",
      "ownerService": "cargo-vehicle-service",
      "description": "车辆业务资源",
      "abacProtected": true,
      "status": "ACTIVE",
      "actionCodes": ["READ", "CREATE", "UPDATE"]
    }
  ],
  "entities": [
    {
      "resourceType": "vehicle",
      "ownerService": "cargo-vehicle-service",
      "schemaName": "cargo",
      "tableName": "vehicle",
      "primaryKeyField": "id",
      "tenantField": "tenant_id",
      "organizationField": "organization_id",
      "userFields": ["created_by"],
      "tenantVisible": true,
      "status": "ACTIVE",
      "fields": [
        {
          "fieldName": "id",
          "dataType": "bigint unsigned",
          "columnComment": "车辆主键",
          "primaryKey": true,
          "indexed": true,
          "sensitive": false,
          "defaultMaskStrategy": "NONE",
          "tenantVisible": true
        },
        {
          "fieldName": "contact_phone",
          "dataType": "varchar(32)",
          "columnComment": "联系电话",
          "primaryKey": false,
          "indexed": false,
          "sensitive": true,
          "defaultMaskStrategy": "PARTIAL_MASK",
          "tenantVisible": true
        }
      ]
    }
  ]
}
```

### 3.1 动作配置规则

- `actionCode` 只保存动作，不包含资源前缀
- 使用大写稳定编码，例如 `READ`、`CREATE`、`UPDATE`、`PUBLISH`、`DELETE`、`ASSIGN`、`BID`
- 禁止使用 `vehicle:read` 形式
- 已被使用的动作不要改编码；不再使用时设置为 `DISABLED`

### 3.2 资源配置规则

- `resourceType` 使用小写稳定编码
- 一个资源只能由一个服务负责
- `abacProtected=true` 表示该资源无 ABAC 权限包时默认拒绝管理数据访问

### 3.3 ABAC 实体配置规则

- 表和字段必须来自扫描结果，不要手工猜测数据库字段
- `tenantField` 必填，并且必须存在于字段列表
- `organizationField` 可选；组织范围规则需要该字段
- `userFields` 只能选择与用户 ID 类型兼容的字段
- `primaryKeyField`、`tenantField`、`organizationField`、`userFields` 都必须包含在 `fields` 中
- 脱敏策略只允许 `NONE`、`PARTIAL_MASK`、`FULL_MASK`

## 4. 配置租户 RBAC

### 4.1 创建平台角色模板

平台角色模板只能由平台超级管理员创建，创建后不可修改或删除：

```http
POST /api/v1/modeler/platform-roles
Authorization: Bearer <平台超级管理员 accessToken>
Content-Type: application/json

{
  "code": "SALES_MANAGER_TEMPLATE",
  "name": "销售经理模板",
  "description": "平台提供给租户使用的只读角色模板"
}
```

使用 `GET /api/v1/modeler/platform-roles` 查询全部平台角色模板。

### 4.2 创建租户角色

```http
POST /api/v1/roles
Authorization: Bearer <租户超级管理员 accessToken>
Content-Type: application/json

{
  "code": "VEHICLE_MANAGER",
  "name": "车辆管理员",
  "description": "负责车辆资料维护",
  "scopeType": "TENANT"
}
```

### 4.3 保存角色权限

先用 `GET /api/v1/permissions/catalog` 获取可选资源和动作，再整体覆盖角色权限：

```http
PUT /api/v1/permissions/roles/{roleId}
Authorization: Bearer <租户超级管理员 accessToken>
Content-Type: application/json

[
  {"resourceType": "vehicle", "actionCode": "READ"},
  {"resourceType": "vehicle", "actionCode": "CREATE"},
  {"resourceType": "vehicle", "actionCode": "UPDATE"}
]
```

### 4.4 绑定用户、组织和角色

组织和成员关系由组织服务维护。权限服务只保存角色绑定：

```http
POST /api/v1/role-bindings
Authorization: Bearer <租户超级管理员 accessToken>
Content-Type: application/json

{
  "userId": 1001,
  "organizationId": 2001,
  "roleId": 3001
}
```

使用 `GET /api/v1/role-bindings` 查询，使用 `DELETE /api/v1/role-bindings/{bindingId}` 删除。

## 5. 配置租户 ABAC 权限包

```http
POST /api/v1/abac/packages
Authorization: Bearer <租户超级管理员 accessToken>
Content-Type: application/json

{
  "id": null,
  "code": "STORE_VEHICLE_ACCESS",
  "name": "门店车辆权限包",
  "description": "允许读取本组织及下级组织车辆，并部分遮蔽联系方式",
  "status": "ACTIVE",
  "version": 0,
  "rowRules": [
    {
      "entityId": 1,
      "scopeType": "ORGANIZATION_AND_DESCENDANTS",
      "userField": null
    }
  ],
  "columnRules": [
    {
      "fieldId": 10,
      "maskStrategy": "PARTIAL_MASK",
      "trustedNetworkOnly": false,
      "timeStart": null,
      "timeEnd": null,
      "deviceTypes": [],
      "browsers": []
    }
  ],
  "bindings": [
    {
      "subjectType": "ORGANIZATION",
      "subjectId": 2001
    }
  ]
}
```

行范围只允许：

- `OWN_ORGANIZATION`：当前组织
- `ORGANIZATION_AND_DESCENDANTS`：当前组织及全部下级
- `TENANT`：当前租户
- `USER`：当前用户；必须同时指定该实体已登记的 `userField`

绑定优先级固定为：用户直接绑定 > 当前组织向上最近的组织绑定 > 无权限包。多个权限包不会合并。

## 6. 首次配置注意事项

- 清空模型后，普通租户用户默认没有业务 API 权限
- 受保护资源没有 ABAC 权限包时默认拒绝
- 平台超级管理员仍可进入平台业务建模器
- 建议先配置权限服务、组织服务和账号服务资源，再配置车辆、线索和竞拍资源
- 先给租户超级管理员配置角色权限和角色绑定，再配置普通用户
- 修改动作、资源或实体编码前，先确认没有租户角色权限或 ABAC 规则引用
- 配置完成后等待最多 30 秒让多实例 Casbin 定时重载；当前实例会在事务提交后立即重载

## 7. 配置完成检查

至少确认以下内容：

1. `GET /api/v1/modeler/catalog` 能返回动作、资源及实体字段
2. `GET /api/v1/roles` 能返回租户角色
3. `GET /api/v1/permissions/roles/{roleId}` 能返回资源动作列表
4. `GET /api/v1/role-bindings` 能返回用户组织角色绑定
5. `GET /api/v1/abac/packages` 能返回权限包及规则
6. 无角色策略时 RBAC 返回拒绝
7. 无 ABAC 权限包时受保护管理数据返回拒绝
8. 用户权限包覆盖组织权限包，最近组织权限包覆盖更远祖先权限包
