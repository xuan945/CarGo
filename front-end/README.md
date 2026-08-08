# CarGo Frontend

基于 Vue 3、Vite、JavaScript、Pinia、Vue Router、Element Plus 与 MSW 的 CarGo 前端。

## 本地运行

```bash
npm install
npm run dev
```

开发环境默认对全部领域启用契约 Mock。演示账号为 `admin`，密码为 `cargo1234`。

连接 UAT 时运行：

```bash
npm run dev:uat
```

UAT 模式的认证请求通过开发代理连接 `http://172.26.99.163`，不会被 MSW 拦截；当前尚未部署到 UAT 网关的车辆、线索、拍卖、组织、权限和建模器仍使用契约 Mock。生产 UAT 构建使用 `npm run build:uat`，API 地址保持同源 `/api/v1`，避免跨域和在构建产物中固化服务器地址。

默认的 `npm run dev` 会按路径代理到本机微服务（认证 8101、组织 8102、权限 8103、车辆 8104、线索 8105、拍卖 8106），不依赖网关路由。用 `npm run dev:mock` 才会启动全领域 MSW Mock；其配置在 `.env.mock`，供离线页面开发和 E2E 使用。UAT 仍由 `.env.uat` 控制，待网关上线后从 `VITE_MOCK_DOMAINS` 移除相应领域即可。

平台入口的可见性由 `VITE_PLATFORM_SUPER_ADMIN_USER_IDS` 控制，仅用于菜单和路由体验；其值应与权限服务的 `CARGO_PERMISSION_PLATFORM_SUPER_ADMIN_USER_IDS` 保持一致。`VITE_TENANT_SUPER_ADMIN_USER_IDS` 同样只控制权限中心的体验层可见性；后端仍是权限与租户开通的最终判定者。

## 验证

```bash
npm run lint
npm test
npm run build
npm run build:uat
```

## 数据与安全边界

- 浏览器只访问 `VITE_API_BASE_URL` 指向的网关，不直连数据库或微服务端口。
- Access Token 只保存在运行时内存；Refresh Token 限于当前浏览器会话。
- 页面可隐藏无权限入口，但每次写操作仍以服务端 403 为最终结论。
- 二手车检测报告是车源的内嵌字段，编辑会整体覆盖，不提供独立版本页。
- Mock handler 明确对应真实接口，不代表领域服务已在 UAT 上线。
