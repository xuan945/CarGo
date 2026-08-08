package com.cargo.flashsale.client;

import com.cargo.common.exception.BusinessException;
import com.cargo.flashsale.config.FlashSaleProperties;
import com.cargo.flashsale.token.BackOfficeTokenVerifier.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * 秒杀服务的权限中心客户端
 *
 * 所有后台活动与订单管理操作均由权限中心决策，权限服务异常时默认拒绝
 */
@Component
public class PermissionClient {
    private final FlashSaleProperties properties;
    private final RestClient client;

    /** 创建权限中心客户端。 */
    public PermissionClient(FlashSaleProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder()
                .baseUrl(properties.permissionBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    /** 强制执行一项 flash_sale 或 flash_sale_order 权限。 */
    public void require(CurrentUser user, String action, Long organizationId) {
        try {
            Decision decision = client.post()
                    .uri("/internal/authorization/check")
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .body(new Check(user.userId(), user.tenantId(), action, resourceType(action), organizationId))
                    .retrieve()
                    .body(Decision.class);
            if (decision == null || !decision.allowed()) {
                throw new BusinessException("POLICY_DENIED", "当前用户没有秒杀管理权限", HttpStatus.FORBIDDEN);
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException("PERMISSION_SERVICE_UNAVAILABLE", "权限中心不可用，拒绝操作", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /** 从资源动作编码中提取资源类型。 */
    private String resourceType(String action) {
        return action.substring(0, action.indexOf(':'));
    }

    private record Check(long userId, long tenantId, String action, String resourceType, Long resourceOrganizationId) { }
    private record Decision(boolean allowed, String reason) { }
}
