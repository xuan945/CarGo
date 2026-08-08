package com.cargo.vehicle.client;

import com.cargo.common.exception.BusinessException;
import com.cargo.vehicle.config.OrganizationServiceProperties;
import com.cargo.vehicle.dto.OrganizationAbacContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * 组织服务内部客户端
 *
 * 读取权威门店类型及用户组织层级，车辆服务不信任客户端提交的组织范围。
 */
@Component
public class OrganizationScopeClient {
    private final OrganizationServiceProperties properties;
    private final RestClient client;

    /** 创建组织范围客户端。 */
    public OrganizationScopeClient(OrganizationServiceProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.baseUrl()).build();
    }

    /** 要求组织为指定且启用的门店类型。 */
    public void requireStore(long tenantId, long organizationId, String storeBusinessType) {
        try {
            Scope scope = client.get()
                    .uri(uri -> uri.path("/internal/organizations/{id}/vehicle-scope")
                            .queryParam("tenantId", tenantId)
                            .build(organizationId))
                    .header("X-Internal-Token", properties.token())
                    .retrieve()
                    .body(Scope.class);
            boolean validStore = scope != null
                    && "STORE".equals(scope.orgType())
                    && storeBusinessType.equals(scope.storeBusinessType())
                    && "ACTIVE".equals(scope.status());
            if (!validStore) {
                throw invalidStore();
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    /** 读取用户当前组织、祖先、后代及租户组织集合。 */
    public OrganizationAbacContext getAbacContext(long tenantId, long userId) {
        try {
            OrganizationAbacContext context = client.get()
                    .uri(uri -> uri.path("/internal/organizations/users/{userId}/abac-context")
                            .queryParam("tenantId", tenantId)
                            .build(userId))
                    .header("X-Internal-Token", properties.token())
                    .retrieve()
                    .body(OrganizationAbacContext.class);
            if (context == null || context.organizationId() == null) {
                throw unavailable();
            }
            return context;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    /** 构造门店类型不合法错误。 */
    private BusinessException invalidStore() {
        return new BusinessException(
                "INVALID_STORE_ORGANIZATION",
                "组织不是可用的目标门店",
                HttpStatus.BAD_REQUEST
        );
    }

    /** 构造组织服务不可用错误。 */
    private BusinessException unavailable() {
        return new BusinessException(
                "ORGANIZATION_SERVICE_UNAVAILABLE",
                "组织服务不可用，拒绝访问车辆数据",
                HttpStatus.SERVICE_UNAVAILABLE
        );
    }

    private record Scope(
            long organizationId,
            long tenantId,
            String orgType,
            String storeBusinessType,
            String status
    ) { }
}
