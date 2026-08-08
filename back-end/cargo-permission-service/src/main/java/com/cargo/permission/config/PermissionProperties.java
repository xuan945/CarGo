package com.cargo.permission.config;

import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 权限中心内部服务配置。
 *
 * internalToken：业务服务调用授权校验接口时必须携带的共享令牌。
 * platformSuperAdminUserIds：允许维护业务资源目录的账号 ID 集合。
 * casbinAutoReloadSeconds：多实例定时刷新 Casbin 内存策略的间隔秒数。
 * schemaScanTimeoutSeconds：单条 information_schema 查询的最大执行秒数。
 */
@ConfigurationProperties(prefix = "cargo.permission")
public record PermissionProperties(
        String internalToken,
        Set<Long> platformSuperAdminUserIds,
        long casbinAutoReloadSeconds,
        int schemaScanTimeoutSeconds
) { }
