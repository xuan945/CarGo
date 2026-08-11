package com.cargo.flashsale.client;

import com.cargo.common.exception.BusinessException;
import com.cargo.flashsale.config.FlashSaleProperties;
import com.cargo.flashsale.dto.OrganizationAbacContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * 秒杀服务读取当前用户的可信组织 ABAC 上下文
 *
 * 活动表通过 vehicle_id 继承新车车源的行级权限，组织范围不得由前端传入
 */
@Component
public class OrganizationScopeClient {
    private final FlashSaleProperties properties;
    private final RestClient client;

    /** 创建组织范围内部客户端。 */
    public OrganizationScopeClient(FlashSaleProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.organizationBaseUrl()).build();
    }

    /** 获取当前用户在激活租户的组织层级上下文。 */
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
}
