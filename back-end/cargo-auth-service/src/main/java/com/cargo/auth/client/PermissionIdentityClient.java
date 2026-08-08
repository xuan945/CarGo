package com.cargo.auth.client;

import com.cargo.auth.config.PermissionServiceProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 向权限中心读取真实平台与租户管理员身份，不依赖前端白名单。 */
@Component
public class PermissionIdentityClient {
    private final PermissionServiceProperties properties;
    private final RestClient client;

    public PermissionIdentityClient(PermissionServiceProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.baseUrl()).build();
    }

    public Identity resolve(long userId, long tenantId) {
        Boolean platform = client.post().uri("/internal/authorization/platform-super-admins/check")
                .header("X-Internal-Token", properties.internalToken()).body(userId).retrieve()
                .body(PlatformCheck.class).allowed();
        Boolean tenant = client.post().uri("/internal/authorization/tenant-super-admins/check")
                .header("X-Internal-Token", properties.internalToken()).body(new TenantCheck(tenantId, userId)).retrieve()
                .body(TenantCheckResponse.class).allowed();
        return new Identity(Boolean.TRUE.equals(platform), Boolean.TRUE.equals(tenant));
    }

    public record Identity(boolean platformSuperAdmin, boolean tenantSuperAdmin) { }
    private record PlatformCheck(boolean allowed) { }
    private record TenantCheck(long tenantId, long userId) { }
    private record TenantCheckResponse(boolean allowed) { }
}
