package com.cargo.auction.security;

import com.cargo.auction.client.PermissionClient;
import com.cargo.auction.token.AccessTokenVerifier;
import com.cargo.common.exception.BusinessException;
import com.cargo.common.security.RbacAuthorizationGateway;
import com.cargo.common.security.RbacAuthorizationDecision;
import com.cargo.common.security.JwtAuthenticationContext;
import com.cargo.common.security.JwtAuthenticationGateway;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 拍卖服务 RBAC 授权网关
 *
 * 只接受后台账号令牌并校验拍卖管理资源动作。外部买家的公开读取和实时出价使用
 * 独立消费者身份边界，不经过本后台 RBAC 切面。
 */
@Component
public class AuctionRbacAuthorizationGateway implements RbacAuthorizationGateway, JwtAuthenticationGateway {
    private final AccessTokenVerifier tokenVerifier;
    private final PermissionClient permissionClient;

    /**
     * 创建拍卖服务授权网关
     */
    public AuctionRbacAuthorizationGateway(
            AccessTokenVerifier tokenVerifier,
            PermissionClient permissionClient
    ) {
        this.tokenVerifier = tokenVerifier;
        this.permissionClient = permissionClient;
    }

    /**
     * 在 Web Filter 中校验后台或消费者 JWT
     */
    @Override
    public Object authenticate(String authorizationHeader) {
        return tokenVerifier.verify(authorizationHeader);
    }

    /**
     * 使用 Filter 建立的身份校验拍卖资源动作
     */
    @Override
    public RbacAuthorizationDecision require(
            String action,
            boolean externalCustomerAllowed
    ) {
        AccessTokenVerifier.CurrentUser user = JwtAuthenticationContext.requirePrincipal(
                AccessTokenVerifier.CurrentUser.class
        );
        if (user.externalCustomer()) {
            if (externalCustomerAllowed) {
                return RbacAuthorizationDecision.allowed(user);
            }
            throw new BusinessException(
                    "POLICY_DENIED",
                    "外部交易用户不能访问后台管理接口",
                    HttpStatus.FORBIDDEN
            );
        }
        PermissionClient.Decision decision = permissionClient.require(user, action, null);
        return new RbacAuthorizationDecision(decision.reason(), user);
    }
}
