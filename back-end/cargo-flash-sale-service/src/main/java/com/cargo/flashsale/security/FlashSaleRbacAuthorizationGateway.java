package com.cargo.flashsale.security;

import com.cargo.common.exception.BusinessException;
import com.cargo.common.security.JwtAuthenticationContext;
import com.cargo.common.security.JwtAuthenticationGateway;
import com.cargo.common.security.RbacAuthorizationGateway;
import com.cargo.common.security.RbacAuthorizationDecision;
import com.cargo.flashsale.client.PermissionClient;
import com.cargo.flashsale.token.BackOfficeTokenVerifier;
import com.cargo.flashsale.token.BackOfficeTokenVerifier.CurrentUser;
import com.cargo.flashsale.token.CustomerTokenVerifier;
import org.springframework.stereotype.Component;

/**
 * 秒杀服务 RBAC 授权网关
 *
 * 使用后台令牌校验器建立可信用户上下文，再调用权限中心完成活动或订单资源动作
 * 校验。消费者下单接口不标记后台权限注解，因此不会进入本授权网关。
 */
@Component
public class FlashSaleRbacAuthorizationGateway implements RbacAuthorizationGateway, JwtAuthenticationGateway {
    private final BackOfficeTokenVerifier tokenVerifier;
    private final CustomerTokenVerifier customerTokenVerifier;
    private final PermissionClient permissionClient;

    /**
     * 创建秒杀服务授权网关
     */
    public FlashSaleRbacAuthorizationGateway(
            BackOfficeTokenVerifier tokenVerifier,
            CustomerTokenVerifier customerTokenVerifier,
            PermissionClient permissionClient
    ) {
        this.tokenVerifier = tokenVerifier;
        this.customerTokenVerifier = customerTokenVerifier;
        this.permissionClient = permissionClient;
    }

    /**
     * 在 Web Filter 中校验后台或消费者 JWT
     */
    @Override
    public Object authenticate(String authorizationHeader) {
        try {
            return tokenVerifier.verify(authorizationHeader);
        } catch (BusinessException ignored) {
            return customerTokenVerifier.verifyPrincipal(authorizationHeader);
        }
    }

    /**
     * 使用 Filter 建立的后台身份校验秒杀资源动作
     */
    @Override
    public RbacAuthorizationDecision require(
            String action,
            boolean externalCustomerAllowed
    ) {
        CurrentUser user = JwtAuthenticationContext.requirePrincipal(CurrentUser.class);
        PermissionClient.Decision decision = permissionClient.require(user, action, null);
        return new RbacAuthorizationDecision(decision.reason(), user);
    }
}
