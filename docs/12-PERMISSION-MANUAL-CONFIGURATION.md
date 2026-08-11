# CarGo 权限手工配置指南（当前接口）

## 1. 平台业务建模器

平台超级管理员进入六个页面，依次维护平台角色、动作、资源、ABAC 实体字段、ABAC 父子实体和 ABAC 能力。完整模型通过 `GET/PUT /api/v1/modeler/catalog` 直接保存。

资源必须选择已有动作；ABAC 实体必须指定安全的主键和租户字段，组织字段可选，用户字段必须是真实存在且可与用户 ID 比较的列。

## 2. 扫描与快照

1. 调用 `POST /api/v1/modeler/schema-scans`。
2. 检查返回的表和字段，不读取业务数据。
3. 设置表的行/列开放开关和字段默认掩码。
4. 调用 `POST /api/v1/modeler/schema-scans/{scanId}/confirm`。
5. 租户管理员通过 `/abac/packages/sensitive-fields/pull` 拉取最新字段。

临时 scanId 存于服务内存，重启后失效；确认后才生成持久化快照版本。

## 3. 租户角色和 RBAC

1. `POST /api/v1/roles` 创建租户角色。
2. `PUT /api/v1/permissions/roles/{roleId}` 覆盖角色资源动作。
3. `POST /api/v1/role-bindings` 把角色绑定给用户和组织。

新增平台动作不会自动授予现有角色。组织 ID 不参与 Casbin 范围推导，仅作为角色绑定管理上下文。

## 4. ABAC 权限包

```json
{
  "id": null,
  "code": "STORE_DATA_ACCESS",
  "name": "门店数据权限",
  "schemaSnapshotId": "snapshot-id",
  "status": "ACTIVE",
  "version": 0,
  "rowRules": [{
    "entityId": 1,
    "parentMode": "ALL",
    "selfMode": "ALL",
    "childMode": "NONE",
    "ownershipField": null
  }],
  "columnRules": [{
    "entityId": 1,
    "trustedNetworkOnly": true,
    "timeRanges": [{"start":"09:00","end":"18:00"}],
    "pcOnly": true,
    "chromiumBrowserOnly": true
  }],
  "bindings": [{"subjectType":"ORGANIZATION","subjectId":100}]
}
```

- 三个方向只允许 `NONE/ALL/USER`。
- 任一方向为 `USER` 时必须填写 `ownershipField`。
- 包绑定只允许 `USER/ORGANIZATION`。
- 生效优先级为用户直接包、最近组织包、无包拒绝；多个包不合并。

## 5. 敏感字段

租户通过 `GET/PUT /api/v1/abac/packages/sensitive-fields` 维护唯一当前配置。掩码策略为 `NONE/PARTIAL_MASK/FULL_MASK`。平台字段默认掩码是租户未覆盖时的回退值，租户当前配置可覆盖它。

## 6. 排障

- RBAC 拒绝：检查角色绑定、角色状态、资源动作关联和角色权限。
- ABAC 拒绝：检查实体已启用且开放行规则、权限包绑定、组织上下文和非空组织范围。
- USER 模式异常：检查 ownershipField 已登记且 Repository 支持该字段。
- 字段未脱敏：检查实体开放列规则、租户敏感字段、权限包环境条件和业务 Response Mapper。
