package com.cargo.auth.client;

import com.cargo.auth.config.PermissionServiceProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * 权限中心身份识别内部客户端
 *
 * 认证服务在签发登录响应和切换租户响应时，通过受信内部接口读取用户的平台超级
 * 管理员与当前租户超级管理员身份。该客户端不信任前端提交的角色标识，也不自行
 * 查询权限表，身份判定始终以权限中心为唯一来源。
 */
@Component
public class PermissionIdentityClient {
    private final PermissionServiceProperties properties;
    private final RestClient client;

    public PermissionIdentityClient(PermissionServiceProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.baseUrl()).build();
    }

    /**
     * 查询用户的平台和当前租户管理员身份
     */
    public Identity resolve(long userId, long tenantId) {
        // 查询用户是否为平台管理员
        PlatformCheck platformResponse = client.post()
                .uri("/internal/authorization/platform-super-admins/check")
                .header("X-Internal-Token", properties.internalToken())
                .body(userId)
                .retrieve()
                .body(PlatformCheck.class);

        // 查询用户是否为租户管理员
        TenantCheckResponse tenantResponse = client.post()
                .uri("/internal/authorization/tenant-super-admins/check")
                .header("X-Internal-Token", properties.internalToken())
                .body(new TenantCheck(tenantId, userId))
                .retrieve()
                .body(TenantCheckResponse.class);

        // 返回是否为平台/租户管理员
        boolean platform = platformResponse != null && platformResponse.allowed();
        boolean tenant = tenantResponse != null && tenantResponse.allowed();
        return new Identity(platform, tenant);
    }

    /**
     * 权限中心返回的管理员身份摘要
     *
     * - platformSuperAdmin：用户是否为平台超级管理员。
     * - tenantSuperAdmin：用户是否为当前租户超级管理员。
     */
    public record Identity(
            boolean platformSuperAdmin,
            boolean tenantSuperAdmin
    ) {}

    /**
     * 平台超级管理员内部校验响应
     */
    private record PlatformCheck(
            boolean allowed
    ) {}

    /**
     * 租户超级管理员内部校验请求
     */
    private record TenantCheck(
            long tenantId,
            long userId
    ) {}

    /**
     * 租户超级管理员内部校验响应
     */
    private record TenantCheckResponse(
            boolean allowed
    ) {}
}
