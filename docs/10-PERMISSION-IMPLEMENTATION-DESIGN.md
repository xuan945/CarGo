# CarGo 权限实施设计

> 【2026-08 权限重构】本文件中的 ReBAC、关系元组授权和旧租户 ABAC 单快照设计将被替换；实施依据为 [重构计划](11-PERMISSION-REFACTOR-PLAN.md)。

## 1. 目标与原则

本设计将权限控制拆为相互解耦的三层：RBAC 控制“能否进入 API”，ABAC 控制“进入后能看到哪些行、哪些字段”，ReBAC 仅处理销售线索的关系型访问。三者都由后端执行；前端只做菜单、按钮和提示层的体验控制。

```text
HTTP Request
  → RBAC API 粗粒度拦截
  → 业务 Service / Mapper
  → ABAC 行级 SQL 改写
  → 业务 DTO
  → ABAC 列级 JSON 脱敏
  → Response
```

- 默认拒绝：权限中心不可用、请求上下文缺失、SQL 无法安全解析、策略无法识别时，受保护接口拒绝执行，不能降级为全量数据。
- 租户隔离优先：所有 ABAC 条件首先固定 `tenant_id = 当前租户`，随后才追加组织、本人与环境条件。
- 无 API—表映射：RBAC 使用“API—行为”映射识别动作；ABAC 在数据访问层根据实际 SQL 表和资源字段模型判断，二者不建立映射。
- 无任意脚本：不支持 SQL、SpEL、JavaScript、正则脚本或 Casbin matcher 输入；仅允许目录发布的属性、运算符和值。
- 不能靠前端保护数据：前端隐藏、CSS 隐藏、路由守卫都不是数据安全措施。

## 2. 模型适用范围

| 资源 | RBAC | ABAC 行级 | ABAC 列级 | ReBAC |
| --- | --- | --- | --- | --- |
| `vehicle` | 是 | 是 | 是 | 否 |
| `pre_owned_vehicle` | 是 | 是 | 是 | 否 |
| `auction` | 是 | 是 | 是 | 否 |
| `organization` | 是 | 是 | 是 | 否 |
| `role` | 是 | 是 | 是 | 否 |
| `organization_user_membership` | 是 | 是 | 是 | 否 |
| `sales_lead` | 是 | 否 | 联系方式由 Lead 专用规则处理 | 是 |

`sales_lead` 不使用 ABAC：销售人员是否能查看、跟进、查看联系方式由其是否为线索负责人或线索管理者等关系事实决定。不得将组织范围 ABAC 规则扩展到 Lead，以免弱化负责人关系约束。

## 3. 管理角色与操作边界

| 操作 | 平台超级管理员 | 租户超级管理员 | 其他用户 |
| --- | --- | --- | --- |
| 业务建模器、数据库扫描、发布目录 | 可 | 不可 | 不可 |
| 系统级通用角色、API—行为映射 | 可 | 只读 | 不可 |
| 当前租户角色与 Casbin RBAC 策略 | 可 | 可 | 不可 |
| 当前租户 ABAC 属性/行/列策略 | 可 | 可 | 不可 |
| 权限矩阵、关系图、授权预览、审计 | 可 | 仅当前租户 | 不可 |

平台超级管理员由部署配置 `CARGO_PERMISSION_PLATFORM_SUPER_ADMIN_USER_IDS` 识别，不能被可编辑策略授予。租户超级管理员是当前租户内置、启用的 `TENANT_SUPER_ADMIN` 角色绑定；权限管理接口必须在后端统一校验这一条件。

## 4. RBAC：API 入口粗粒度控制

### 4.1 责任

RBAC 只回答“当前角色是否允许执行该 API 对应的业务动作”，例如 `vehicle:update`、`auction:update`、`lead:follow`。Casbin 使用用户—角色—租户/组织域关系和角色策略做判断，不承担行级范围或字段可见性。

### 4.2 API—行为映射

业务建模器维护稳定动作及 API 映射：

```text
PATCH /api/v1/vehicles/{id}
  → vehicle:update
  → resourceType=vehicle, action=update
```

映射是 RBAC 拦截的唯一来源。业务服务启动时从发布目录同步本服务路径映射，入口拦截器按 HTTP Method 和路径模板取动作并调用权限中心；无法匹配且接口未标记公开时拒绝。业务服务不手工维护表名或数据范围。

### 4.3 公开和内部接口

- 明确标记的注册、登录、公开车辆/拍卖浏览、匿名线索创建可绕过 RBAC。
- 内部服务接口使用 `X-Internal-Token`，不接受浏览器调用；仍必须限定服务身份和租户参数。
- 出价、组织变更、角色修改等写接口在 RBAC 后继续执行资源归属、版本号、状态机、幂等键等业务校验。

## 5. ABAC：行级数据控制

### 5.1 系统级候选项

业务建模器只决定租户管理员可以看到、可以选择哪些 ABAC 能力。发布目录必须包含：

```json
{
  "abacCapabilities": {
    "rowScopeModes": [
      "OWN_ORGANIZATION",
      "TENANT",
      "ORGANIZATION_AND_DESCENDANTS",
      "SELF"
    ],
    "columnConditionAttributes": [
      "environment.network",
      "environment.time"
    ],
    "rebacRelationCodes": ["LEAD_ASSIGNEE", "LEAD_MANAGER"]
  }
}
```

| 行级范围 | SQL 含义 |
| --- | --- |
| `OWN_ORGANIZATION` | `organization_id IN (当前用户有效所属组织)` |
| `TENANT` | 仅追加固定租户条件，不限制组织 |
| `ORGANIZATION_AND_DESCENDANTS` | `organization_id IN (当前组织及其下级组织闭包)` |
| `SELF` | `owner_user_id = 当前用户`；资源未声明 owner 字段时不可选 |

业务建模器不会保存任何租户策略，也不会根据扫描结果自动启用一种范围。扫描只提供资源表、租户字段、组织字段、主键字段、可选 owner 字段的候选模型。

### 5.2 租户配置模型

每个租户单独保存一份 `tenant_abac_policy`，使用 `version` 乐观锁。该快照包含：

- `selectedAttributes`：租户选择的已发布属性、受控运算符和值；用于策略解释与环境评估。
- `rowPolicies`：`roleId + resourceType + action + scopeMode`。
- `columnPolicies`：`roleId + resourceType + fieldCode + maskStrategy + conditions`。

同一个租户不同角色可使用不同范围；不同租户也可把同一列配置为公开、局部掩码或全隐藏。权限目录的字段敏感级别是系统建议，租户列策略才是实际处理方式。

### 5.3 请求上下文

每个受保护请求在认证和 RBAC 成功后创建不可变 `AbacRequestContext`，至少包含：

```text
userId, tenantId, roleIds,
organizationIds, descendantOrganizationIds,
requestNetwork, requestTime, requestId
```

上下文存入 `ThreadLocal` 前必须清理旧值；无论成功、异常或异步分支均在 `finally` 清理。异步任务、MQ 消费和定时任务不得继承 HTTP ThreadLocal，必须明确构造系统上下文或使用受限内部身份。

### 5.4 SQL 改写

车辆、组织、拍卖服务使用 MyBatis-Plus `DataPermissionHandler` 或原生 MyBatis `Interceptor`。Interceptor 使用 JSqlParser 解析 `SELECT`、`UPDATE`、`DELETE`，而非字符串拼接：

1. 从 SQL AST 识别目标表和表别名。
2. 从已发布资源模型找出表的 `tenantField`、`organizationField`、可选 `ownerField`。
3. 从当前租户策略和 `AbacRequestContext` 取得对该资源/动作有效的范围。
4. 将 `tenant_id = :tenantId` 与范围谓词以 `AND` 合并到现有 `WHERE`。
5. 对多表查询，分别为受控资源表追加限定；无法确定别名或资源模型时拒绝查询。

所有受控 Mapper SQL 必须为表指定别名，且不能使用 `SELECT *`。新增受控表时，先在业务建模器声明租户/组织/owner 字段，再允许接入 Mapper。

`INSERT` 不通过行过滤改写；创建、移动组织、转移归属等写入通过业务 Service 显式比较当前上下文与目标 `tenant_id`、`organization_id`。`UPDATE`、`DELETE` 同时要求 RBAC 允许且 SQL 改写后的范围命中，否则视为无权而非“更新 0 行成功”。

## 6. ABAC：列级敏感数据控制

租户管理员从数据库扫描出的列中标记敏感列，并为每个字段设置全隐藏、局部掩码或按角色可见。条件只允许：

- `environment.network`：例如公司 VPN、办公网、允许 IP 区域。
- `environment.time`：例如工作日 09:00–18:00。

Spring MVC 在 Jackson 序列化阶段评估列策略：条件不满足时删除字段或输出掩码值。实现采用 `BeanSerializerModifier`、属性 Serializer 或响应 DTO 的受控视图；不得用 AOP 在 Controller 返回后修改通用 `Map`，也不得把明文写进响应缓存。

敏感字段的日志、审计、异常、MQ payload、导出和缓存必须使用相同的脱敏策略。二手车内嵌 `inspection_report_json` 需按字段路径建模，不能因为是 JSON 列而绕开列级规则。

## 7. Lead 专用 ReBAC

Lead 关系事实由业务服务维护、权限中心投影：

```text
USER ── LEAD_ASSIGNEE ──> SALES_LEAD
USER ── LEAD_MANAGER ──> SALES_LEAD / ORGANIZATION
```

读取/跟进线索前，先通过 `lead:read` 或 `lead:follow` 的 RBAC 入口，再判定负责人或管理者关系。负责人可读取和跟进其线索；管理者可读取、分配和查看必要联系人字段。关系撤销、成员停用、重新分配必须同步撤销旧关系。Neo4j 仅用于关系解释、影响分析和复杂路径查询，不是权限关系的唯一事实库。

## 8. 接口契约

| 接口 | 权限 | 说明 |
| --- | --- | --- |
| `GET /api/v1/abac/policies` | 平台/租户超级管理员 | 获取当前租户策略；未配置返回版本 `0` 和空数组。 |
| `PUT /api/v1/abac/policies` | 平台/租户超级管理员 | 保存完整策略快照；按 `version` 乐观锁覆盖。 |
| `GET /api/v1/permissions/catalog` | 平台/租户超级管理员 | 读取已发布目录，为租户策略提供唯一候选项。 |
| `/api/v1/modeler/**` | 仅平台超级管理员 | 系统级目录、扫描、校验、发布与回滚。 |

ABAC 策略接口的完整请求样例见 [接口文档](03-API.md)。接口不接收租户 ID，租户边界一律来自认证令牌。

## 9. 实施顺序与验收

1. 发布带 `abacCapabilities`、资源字段和 Lead 关系类型的目录。
2. 完成平台/租户超级管理员管理面校验，启用租户 ABAC 策略保存与乐观锁。
3. 为组织、车辆、拍卖服务接入 RBAC API 映射拦截和 `AbacRequestContext`。
4. 接入 JSqlParser 行级插件，补齐包含多表、分页、更新、删除、无上下文的自动化测试。
5. 接入 Jackson 列级脱敏，并测试网络、时间、角色、嵌套 JSON、缓存和异常输出。
6. 将 Lead 关系投影及 ReBAC 决策收敛为统一的关系服务；验证重新分配和停用成员会即时失效。

验收重点：RBAC 放行不代表可读取所有行；任何租户都无法读取另一租户数据；不同租户对同一列的敏感策略互不影响；未满足网络/时间条件时响应中不含明文；Lead 非负责人且非管理者即使通过 RBAC 也不能读取或跟进线索。
