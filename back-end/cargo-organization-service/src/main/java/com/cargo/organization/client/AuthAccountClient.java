package com.cargo.organization.client;

import com.cargo.common.exception.BusinessException;
import com.cargo.organization.config.AuthServiceProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import com.cargo.organization.dto.CreateTenantAdminRequest;
import com.cargo.organization.dto.CreateTenantUserRequest;
import com.cargo.organization.dto.CreatedTenantUserResponse;
import com.cargo.organization.dto.TenantUserSummaryResponse;
import java.util.List;

/**
 * 认证服务内部账号验证客户端。
 *
 * 验证当前账号存在、归属当前租户且未停用。
 */
@Component
public class AuthAccountClient {
    private final AuthServiceProperties authServiceProperties;
    private final RestClient restClient;

    public AuthAccountClient(AuthServiceProperties authServiceProperties) {
        this.authServiceProperties = authServiceProperties;
        this.restClient = RestClient.builder().baseUrl(authServiceProperties.baseUrl()).build();
    }

    public void requireActiveUser(long userId, long tenantId) {
        try {
            InternalUserExistenceResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/internal/users/{userId}/existence")
                            .queryParam("tenantId", tenantId)
                            .build(userId))
                    .header("X-Internal-Token", authServiceProperties.token())
                    .retrieve()
                    .body(InternalUserExistenceResponse.class);
            boolean accountCanJoin = response != null
                    && Boolean.TRUE.equals(response.exists())
                    && Boolean.TRUE.equals(response.active())
                    && Long.valueOf(tenantId).equals(response.tenantId());
            if (!accountCanJoin) {
                throw new BusinessException("USER_NOT_AVAILABLE", "用户不存在、未启用或不属于当前租户", HttpStatus.UNPROCESSABLE_ENTITY);
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException("AUTH_SERVICE_UNAVAILABLE", "认证服务不可用，无法验证用户账号", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /** 创建指定租户的首个管理员账号，并且不记录或返回明文密码。 */
    public CreatedTenantAdminResponse createTenantAdmin(long tenantId, String username, String password) {
        try {
            CreatedTenantAdminResponse response = restClient.post()
                    .uri("/internal/users/tenant-admins")
                    .header("X-Internal-Token", authServiceProperties.token())
                    .body(new CreateTenantAdminRequest(tenantId, username, password))
                    .retrieve()
                    .body(CreatedTenantAdminResponse.class);
            if (response == null || response.userId() <= 0 || response.tenantId() != tenantId) {
                throw new IllegalStateException("认证服务返回的租户管理员无效");
            }
            return response;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException("AUTH_SERVICE_UNAVAILABLE", "认证服务不可用，无法创建租户管理员", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /** 将已存在账号加入新租户 */
    public void addUserToTenant(long userId, long tenantId) {
        try {
            restClient.post()
                    .uri("/internal/users/{userId}/tenants/{tenantId}", userId, tenantId)
                    .header("X-Internal-Token", authServiceProperties.token())
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception exception) {
            throw new BusinessException("AUTH_SERVICE_UNAVAILABLE", "认证服务不可用，无法建立用户租户关系", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /** 创建新的普通账号，认证服务返回账号冲突时保留该业务语义 */
    public CreatedTenantUserResponse createTenantUser(CreateTenantUserRequest request) {
        try {
            CreatedTenantUserResponse response = restClient.post()
                    .uri("/internal/users/tenant-users")
                    .header("X-Internal-Token", authServiceProperties.token())
                    .body(request)
                    .retrieve()
                    .body(CreatedTenantUserResponse.class);
            if (response == null || response.userId() <= 0 || !java.util.Objects.equals(response.tenantId(), request.tenantId())) {
                throw new IllegalStateException("认证服务返回的普通用户无效");
            }
            return response;
        } catch (BusinessException exception) {
            throw exception;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode() == HttpStatus.CONFLICT) {
                throw new BusinessException("USERNAME_EXISTS", "用户账号已存在，请使用其他账号", HttpStatus.CONFLICT);
            }
            throw new BusinessException("AUTH_SERVICE_UNAVAILABLE", "认证服务不可用，无法创建普通用户", HttpStatus.SERVICE_UNAVAILABLE);
        } catch (Exception exception) {
            throw new BusinessException("AUTH_SERVICE_UNAVAILABLE", "认证服务不可用，无法创建普通用户", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    public List<TenantUserSummaryResponse> findTenantUsers(long tenantId, String keyword) {
        try {
            TenantUserSummaryResponse[] users = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/internal/users")
                            .queryParam("tenantId", tenantId).queryParam("keyword", keyword).queryParam("limit", 1000).build())
                    .header("X-Internal-Token", authServiceProperties.token())
                    .retrieve().body(TenantUserSummaryResponse[].class);
            return users == null ? List.of() : List.of(users);
        } catch (Exception exception) {
            throw new BusinessException("AUTH_SERVICE_UNAVAILABLE", "认证服务不可用，无法查询租户用户", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /** 按组织成员关系中的用户 ID 批量读取启用账号资料。 */
    public List<TenantUserSummaryResponse> findActiveUsersByIds(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) return List.of();
        try {
            TenantUserSummaryResponse[] users=restClient.post()
                    .uri("/internal/users/summaries")
                    .header("X-Internal-Token",authServiceProperties.token())
                    .body(userIds)
                    .retrieve().body(TenantUserSummaryResponse[].class);
            return users == null ? List.of() : List.of(users);
        } catch (Exception exception) {
            throw new BusinessException("AUTH_SERVICE_UNAVAILABLE", "认证服务不可用，无法读取线索候选人", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    public List<TenantUserSummaryResponse> searchActiveUsers(String keyword) {
        try {
            TenantUserSummaryResponse[] users = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/internal/users/search")
                            .queryParam("keyword", keyword).queryParam("limit", 50).build())
                    .header("X-Internal-Token", authServiceProperties.token())
                    .retrieve().body(TenantUserSummaryResponse[].class);
            return users == null ? List.of() : List.of(users);
        } catch (Exception exception) {
            throw new BusinessException("AUTH_SERVICE_UNAVAILABLE", "认证服务不可用，无法搜索用户", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }
}
