package com.cargo.lead.client;

import com.cargo.common.exception.BusinessException;
import com.cargo.lead.config.LeadProperties;
import com.cargo.lead.dto.OrganizationAbacContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 组织服务客户端，用于校验线索负责人的有效成员关系。 */
@Component
public class OrganizationMembershipClient {
    private final LeadProperties properties;
    private final RestClient client;

    /** 创建组织服务客户端。 */
    public OrganizationMembershipClient(LeadProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.organizationBaseUrl()).build();
    }

    /** 确认用户是线索所属组织或其有效子组织的启用成员。 */
    public void requireActiveMember(long tenantId, long organizationId, long userId) {
        try {
            MemberScope scope = client.get()
                    .uri(builder -> builder
                            .path("/internal/organizations/{organizationId}/memberships/{userId}/descendant-scope")
                            .queryParam("tenantId", tenantId)
                            .build(organizationId, userId))
                    .header("X-Internal-Token", properties.organizationInternalToken())
                    .retrieve()
                    .body(MemberScope.class);
            if (scope == null || !scope.active()) {
                throw invalidAssignee();
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(
                    "ORGANIZATION_SERVICE_UNAVAILABLE",
                    "无法校验线索负责人，拒绝分配",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    /** 读取当前用户在激活租户内的组织层级上下文 */
    public OrganizationAbacContext getAbacContext(long tenantId, long userId) {
        try {
            OrganizationAbacContext context = client.get()
                    .uri(uri -> uri
                            .path("/internal/organizations/users/{userId}/abac-context")
                            .queryParam("tenantId", tenantId)
                            .build(userId))
                    .header("X-Internal-Token", properties.organizationInternalToken())
                    .retrieve()
                    .body(OrganizationAbacContext.class);
            if (context == null || context.organizationId() == null) {
                throw new IllegalStateException("组织服务未返回有效 ABAC 上下文");
            }
            return context;
        } catch (Exception exception) {
            throw new BusinessException(
                    "ORGANIZATION_SERVICE_UNAVAILABLE",
                    "组织服务暂时不可用，请稍后重试",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    private BusinessException invalidAssignee() {
        return new BusinessException(
                "INVALID_LEAD_ASSIGNEE",
                "线索负责人必须是当前组织或其子组织的启用成员",
                HttpStatus.BAD_REQUEST
        );
    }

    private record MemberScope(boolean active) { }
}
