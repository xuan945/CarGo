package com.cargo.flashsale.security;

import com.cargo.common.security.RbacAuthorizationGateway;
import com.cargo.common.security.RbacAuthorizationDecision;
import com.cargo.flashsale.client.PermissionClient;
import com.cargo.flashsale.token.BackOfficeTokenVerifier;
import com.cargo.flashsale.token.BackOfficeTokenVerifier.CurrentUser;
import org.springframework.stereotype.Component;

/**
 * 秒杀服务 RBAC 授权网关
 *
 * 使用后台令牌校验器建立可信用户上下文，再调用权限中心完成活动或订单资源动作
 * 校验。消费者下单接口不标记后台权限注解，因此不会进入本授权网关。
 */
@Component
public class FlashSaleRbacAuthorizationGateway implements RbacAuthorizationGateway {
    private final BackOfficeTokenVerifier tokenVerifier;
    private final PermissionClient permissionClient;

    /**
     * 创建秒杀服务授权网关
     */
    public FlashSaleRbacAuthorizationGateway(
            BackOfficeTokenVerifier tokenVerifier,
            PermissionClient permissionClient
    ) {
        this.tokenVerifier = tokenVerifier;
        this.permissionClient = permissionClient;
    }

    /**
     * 校验后台令牌及其对应的秒杀资源动作
     */
    @Override
    public RbacAuthorizationDecision require(
            String authorizationHeader,
            String action,
            boolean externalCustomerAllowed
    ) {
        CurrentUser user = tokenVerifier.verify(authorizationHeader);
        PermissionClient.Decision decision = permissionClient.require(user, action, null);
        return new RbacAuthorizationDecision(decision.reason(), user);
    }
}
