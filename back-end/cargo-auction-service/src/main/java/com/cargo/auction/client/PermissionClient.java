package com.cargo.auction.client;

import com.cargo.auction.config.AuctionProperties;
import com.cargo.auction.token.AccessTokenVerifier.CurrentUser;
import com.cargo.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 权限中心客户端，授权服务故障时默认拒绝。 */
@Component
public class PermissionClient {
    private final AuctionProperties properties;
    private final RestClient client;

    public PermissionClient(AuctionProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.permissionBaseUrl()).build();
    }

    public void require(CurrentUser user, String action, Long organizationId) {
        if (!allowed(user, action, organizationId)) {
            throw new BusinessException("POLICY_DENIED", "当前用户没有拍卖操作权限", HttpStatus.FORBIDDEN);
        }
    }

    public boolean allowed(CurrentUser user, String action, Long organizationId) {
        try {
            Decision decision = client.post()
                    .uri("/internal/authorization/check")
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .body(new Check(user.userId(), user.tenantId(), action, resourceType(action), organizationId))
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
