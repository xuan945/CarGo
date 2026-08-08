# CarGo 后端

当前已建立 Spring Cloud 风格的 Maven 聚合工程。每项领域能力作为独立服务模块，已包含认证、组织、权限、车辆和线索服务。

## 模块

- `common-core`：统一响应与业务异常。
- `cargo-auth-service`：认证服务，内部按 `controller`、`dto`、`service`、`repository`、`entity`、`token`、`config`、`exception` 分包。
- `cargo-organization-service`：租户组织服务，负责组织树、成员关系、角色分配与 access token 的租户范围校验。
- `cargo-permission-service`：权限中心，使用 jCasbin `SyncedEnforcer` 和 RBAC with domains 模型执行授权，负责角色策略、成员关系投影、策略热加载与业务资源目录发布。
- `cargo-vehicle-service`：新车、二手车车源、检测报告、审核与受信车辆归属查询。
- `cargo-lead-service`：匿名询价/试驾预约、线索分页与详情、负责人分配、跟进状态机、联系方式加密脱敏与审计。
- `cargo-auction-service`：二手车英式拍卖状态机、Redis Lua 原子竞价、卖方回避、限流幂等、自动延时、结拍、结果确认与 Outbox。
- `cargo-flash-sale-service`：新车固定价限量秒杀，使用进程内缓存、Redis、Lua 和 RabbitMQ，实现一人一单与并发不超售。

外部购买与竞拍账号独立保存于 `external_customer_account`，通过 `/api/v1/customer-auth/register` 和
`/api/v1/customer-auth/login` 获取仅供公开交易端使用的 `CUSTOMER` 访问令牌，不加入后台租户、组织或 RBAC。

## 本地启动

先在 MySQL 8 创建 `cargo` 数据库，并显式设置下列变量。首次初始化时将 `CARGO_DB_INIT_MODE` 设为 `always`，分别启动两个服务一次以执行各自表结构脚本；后续应关闭该变量或设为 `never`。

```bash
export CARGO_DB_URL='jdbc:mysql://127.0.0.1:3306/cargo?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC'
export CARGO_DB_USERNAME='cargo'
export CARGO_DB_PASSWORD='your-password'
export CARGO_AUTH_JWT_SECRET='replace-with-a-random-secret-of-at-least-32-characters'
export CARGO_DB_INIT_MODE='always'
mvn -pl cargo-auth-service -am spring-boot:run
```

在另一个终端启动组织服务：

```bash
mvn -pl cargo-organization-service -am spring-boot:run
```

认证接口：`POST /api/v1/auth/register`、`POST /api/v1/auth/login`、`POST /api/v1/auth/refresh`。登录使用 BCrypt 比对密码；refresh token 只可使用一次，使用后立即轮换。

组织接口：`GET /api/v1/organizations/tree`、`POST /api/v1/organizations`、`POST /api/v1/organizations/{id}/memberships`、`PUT /api/v1/memberships/{id}/roles`。组织服务通过 access token 的 `tenantId` 限制查询和写入范围。

启动线索服务前还需配置两个独立的 32 字节 Base64 密钥，以及车辆、组织和权限服务的受信调用令牌：

```bash
export CARGO_LEAD_PRIVACY_KEY='replace-with-a-base64-encoded-32-byte-key'
export CARGO_LEAD_MOBILE_HASH_KEY='replace-with-another-base64-encoded-32-byte-key'
export CARGO_VEHICLE_INTERNAL_TOKEN='replace-with-shared-vehicle-token'
export CARGO_ORGANIZATION_INTERNAL_TOKEN='replace-with-shared-organization-token'
export CARGO_PERMISSION_INTERNAL_TOKEN='replace-with-shared-permission-token'
mvn -pl cargo-lead-service -am spring-boot:run
```
