package com.cargo.auction.client;

import com.cargo.auction.config.AuctionProperties;
import com.cargo.auction.dto.OrganizationAbacContext;
import com.cargo.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 组织服务客户端，竞价前校验卖方组织成员回避。 */
@Component
public class OrganizationMembershipClient {
    private final AuctionProperties properties;
    private final RestClient client;

    public OrganizationMembershipClient(AuctionProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.organizationBaseUrl()).build();
    }

    public boolean isActiveMember(long sellerTenantId, long organizationId, long userId) {
        try {
            MemberScope scope = client.get()
                    .uri(builder -> builder
                            .path("/internal/organizations/{organizationId}/memberships/{userId}/scope")
                            .queryParam("tenantId", sellerTenantId)
                            .build(organizationId, userId))
                    .header("X-Internal-Token", properties.organizationInternalToken())
                    .retrieve()
                    .body(MemberScope.class);
            return scope != null && scope.active();
        } catch (Exception exception) {
            throw new BusinessException(
                    "ORGANIZATION_SERVICE_UNAVAILABLE",
                    "无法校验卖方成员关系，拒绝竞价",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    /** 获取用户当前组织及受信层级范围，用于 ABAC 包解析。 */
    public OrganizationAbacContext getAbacContext(long tenantId, long userId) {
        try {
            OrganizationAbacContext context = client.get()
                    .uri(uri -> uri.path("/internal/organizations/users/{userId}/abac-context")
                            .queryParam("tenantId", tenantId)
                            .build(userId))
                    .header("X-Internal-Token", properties.organizationInternalToken())
                    .retrieve()
                    .body(OrganizationAbacContext.class);
            if (context == null || context.organizationId() == null) {
                throw new IllegalStateException("ABAC 组织上下文为空");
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

    private record MemberScope(boolean active) { }
}
