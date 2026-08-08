# CarGo 后端开发规范

## 目录与模块

- 后端根目录固定为 `CarGo/back-end`。
- 不同业务必须拆分为独立的 Spring Cloud 服务模块。
- 服务模块使用清晰的业务命名，例如：
  - `cargo-auth-service`
  - `cargo-organization-service`
- 公共响应、异常、通用工具放入独立公共模块，例如 `common-core`。

## 服务内部目录

每个服务模块内部按功能分目录，不按技术文件类型随意堆放：

```text
src/main/java/com/cargo/<service>/
├── config/          配置类
├── controller/      HTTP 接口层
├── dto/             接口请求与响应对象
├── entity/          数据库实体
├── exception/       异常处理
├── repository/      数据库访问
├── service/         业务接口
├── service/impl/    业务实现
└── token/           令牌、认证等领域组件（仅需要时存在）
```

## Repository 规范

- 不要为简单数据库访问创建“接口 + 实现类 + jdbc 子目录”的多层抽象。
- 简单 CRUD 优先使用 MyBatis 注解 Mapper。
- 一个 Repository 对应一张核心表或一个清晰的数据访问边界。
- SQL 使用 MyBatis 注解声明。
- 参数必须使用 `#{...}` 预编译绑定，禁止字符串拼接 SQL。

示例：

```java
@Mapper
public interface UserAccountRepository {

    @Select("""
            SELECT id, username, status
            FROM user_account
            WHERE username = #{username}
            """)
    Optional<UserAccount> findByUsername(@Param("username") String username);
}
```

## API 响应规范

统一使用 `ApiResponse`：

```java
ApiResponse.success(data, requestId);
ApiResponse.fail(code, message, requestId);
```

成功响应格式：

```json
{
  "code": "SUCCESS",
  "data": {},
  "requestId": "..."
}
```

失败响应格式：

```json
{
  "code": "ERROR_CODE",
  "message": "错误说明",
  "requestId": "..."
}
```

- Controller 不应自行拼接不统一的响应结构。
- 可预期业务错误抛出 `BusinessException`。
- 全局异常由 `GlobalExceptionHandler` 转换为统一响应。

## 代码风格

代码以人类可读性优先，不要过度简写。

- 不把构造器、条件判断、异常返回、多参数对象创建压缩到一行。
- 复杂判断应拆成具有语义的布尔变量。
- 多参数调用应换行。
- 复杂流程应使用中间变量。
- 一行只表达一个清晰动作。
- 不为了减少行数牺牲可读性。
- 方法内部的每个语义块和必要的安全校验处，使用单行注释说明目的。
- 单行注释末尾不加句号。
- 不为简单 getter/setter、直接返回或已由方法名清楚表达的单行代码添加无意义注释。

示例：

```java
// 读取账号后统一处理不存在、停用和密码错误，避免泄露账号状态
UserAccount user = userRepository.findByAccount(account)
        .orElseThrow(this::badCredentials);

// refresh token 只能使用一次，必须先撤销旧会话再签发新令牌
sessionRepository.revoke(session.getId());
```

推荐：

```java
boolean accountIsActive = "ACTIVE".equals(user.status());
boolean passwordMatches = passwordEncoder.matches(
        request.password(),
        user.passwordHash()
);

if (!accountIsActive || !passwordMatches) {
    throw badCredentials();
}
```

不推荐：

```java
if (!"ACTIVE".equals(user.status()) || !passwordEncoder.matches(request.password(), user.passwordHash())) throw badCredentials();
```

## 注释规范

所有注释使用纯文本多行格式。

禁止在注释中使用以下标记：

```text
<p>
<ul>
<li>
{@code}
{@link}
```

### Controller 与 ServiceImpl 文件头注释

`controller` 和 `service/impl` 下每个文件必须有多行文件头注释，说明文件职责和处理边界。

```java
/**
 * 认证 HTTP 接口控制器
 *
 * 接收登录与注册请求，完成 HTTP 参数校验，
 * 并将业务结果包装为统一响应。
 *
 * 本类不处理密码校验、数据库访问或 JWT 签发。
 */
```

### Controller 与 ServiceImpl 方法注释

`controller` 和 `service/impl` 下每个方法都必须有内容简略的多行注释，包括：

- 构造方法。
- 公共接口方法。
- 私有辅助方法。

```java
/**
 * 接收账号密码登录请求
 * 校验成功后返回一对登录令牌
 */
public ApiResponse<LoginResponse> login(...) {
    ...
}
```

### Entity 类型与文件头注释

- Entity 统一使用普通 Java class，不使用 record。
- Entity 表示可持久化的数据库对象，需要保留无参构造器、字段 getter/setter。
- 插入时应让 MyBatis 回填自增主键；更新时直接修改 Entity 字段。
- 不要为了不可变而让 Entity 使用“插入后再次查询”的方式取得主键。

每个 Entity 必须说明：

- 对应的数据库表。
- 文件作用。
- 每个字段的含义。
- 若存在枚举字段，列出所有枚举值及其含义。

```java
/**
 * 用户账号实体，对应数据库表 user_account
 *
 * 承载认证流程所需的账号数据
 *
 * - id：账号主键，对应 user_account.id。
 * - username：唯一登录名，对应 user_account.username。
 *   枚举值：
 *   - ACTIVE：账号可登录。
 *   - DISABLED：账号被停用。
 */
public class UserAccount {
    private Long id;
    private String username;

    // getter 和 setter
}
```

### DTO 类型与文件头注释

- DTO 统一使用 Java record。
- DTO 只承载接口请求或响应数据，不对应可修改的数据库实体。
- 请求 DTO 通过 Jakarta Validation 注解完成基础参数校验。

每个 DTO 必须说明：

- DTO 用于哪个接口或业务场景。
- 是否对应数据库表。
- 每个字段的含义。
- 敏感字段不得记录到日志或返回给客户端。
- 若存在枚举字段，列出所有枚举值及其含义。

```java
/**
 * 登录接口 POST /api/v1/auth/login 的请求 DTO
 *
 * 接收客户端提交的登录凭据。
 * 本 DTO 不对应数据库表。
 *
 * - account：登录账号，不能为空。
 * - password：用户输入的明文密码，仅用于 BCrypt 比对。
 *   禁止写入日志、响应或数据库。
 */
public record LoginRequest(String account, String password) { }
```

## 安全要求

- 密码只保存 BCrypt 哈希，不保存明文密码。
- JWT 中不得存放密码、手机号、成本、权限明细等敏感信息。
- access token 使用短有效期，不写数据库。
- refresh token 必须具备服务端可撤销状态。
- 数据库只保存 refresh token 的 `jti` 等会话标识，不保存完整 token。
- 匿名接口不得信任客户端传入的租户 ID。
- 多租户资源必须由服务端根据身份、租户和组织上下文进行隔离。
