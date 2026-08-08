package com.cargo.lead.client;

import com.cargo.common.exception.BusinessException;
import com.cargo.lead.config.LeadProperties;
import com.cargo.lead.token.AccessTokenVerifier.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 权限中心客户端，服务不可用时按拒绝处理。 */
@Component
public class PermissionClient {
    private final LeadProperties properties;
    private final RestClient client;

    /** 创建权限中心客户端。 */
    public PermissionClient(LeadProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.permissionBaseUrl()).build();
    }

    /** 要求当前用户具备指定线索权限。 */
    public void require(CurrentUser user, String action, long organizationId) {
        if (!allowed(user, action, organizationId)) {
            throw new BusinessException("POLICY_DENIED", "当前用户没有线索操作权限", HttpStatus.FORBIDDEN);
        }
    }

    /** 返回权限决策，用于联系方式字段级授权。 */
    public boolean allowed(CurrentUser user, String action, long organizationId) {
        return allowed(user.userId(), user.tenantId(), action, organizationId);
    }

    /** 判断候选门店成员是否具备线索跟进权限。 */
    public boolean canFollowLead(long tenantId, long userId, long organizationId) {
        return allowed(userId, tenantId, "sales_lead:follow", organizationId);
    }

    /** 使用指定用户与租户上下文向权限中心请求决策。 */
    private boolean allowed(long userId, long tenantId, String action, long organizationId) {
        boolean result = check(userId, tenantId, action, organizationId);
        if (!result && action.startsWith("sales_lead:")) {
            result = check(userId, tenantId, "lead:" + action.substring("sales_lead:".length()), organizationId);
        }
        return result;
    }

    private boolean check(long userId, long tenantId, String action, long organizationId) {
        try {
            Decision decision = client.post()
                    .uri("/internal/authorization/check")
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .body(new Check(userId, tenantId, action, resourceType(action), organizationId))
                    .retrieve()
                    .body(Decision.class);
            return decision != null && decision.allowed();
        } catch (Exception exception) {
            throw new BusinessException(
                    "PERMISSION_SERVICE_UNAVAILABLE",
                    "权限中心不可用，拒绝操作",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    private record Check(
            long userId,
            long tenantId,
            String action,
            String resourceType,
            Long resourceOrganizationId
    ) { }

    /** 从资源动作编码提取权限中心登记的资源类型 */
    private String resourceType(String action) {
        int separatorIndex = action.indexOf(':');
        if (separatorIndex <= 0) {
            throw new IllegalArgumentException("权限动作编码必须使用资源:动作格式");
        }
        return action.substring(0, separatorIndex);
    }

    private record Decision(boolean allowed, String reason) { }
}
