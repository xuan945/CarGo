package com.cargo.vehicle.security;

import com.cargo.common.security.RbacAuthorizationGateway;
import com.cargo.common.security.RbacAuthorizationDecision;
import com.cargo.common.security.JwtAuthenticationContext;
import com.cargo.common.security.JwtAuthenticationGateway;
import com.cargo.vehicle.client.PermissionClient;
import com.cargo.vehicle.token.AccessTokenVerifier;
import com.cargo.vehicle.token.CurrentUser;
import org.springframework.stereotype.Component;

/**
 * 车辆服务 RBAC 授权网关
 *
 * 将通用切面读取到的后台令牌转换为可信用户上下文，并调用权限中心校验完整的
 * 资源动作编码。车辆组织范围继续由 VehicleAccessService 的 ABAC 流程处理。
 */
@Component
public class VehicleRbacAuthorizationGateway implements RbacAuthorizationGateway, JwtAuthenticationGateway {
    private final AccessTokenVerifier tokenVerifier;
    private final PermissionClient permissionClient;

    /**
     * 创建车辆服务授权网关
     */
    public VehicleRbacAuthorizationGateway(
            AccessTokenVerifier tokenVerifier,
            PermissionClient permissionClient
    ) {
        this.tokenVerifier = tokenVerifier;
        this.permissionClient = permissionClient;
    }

    /**
     * 在 Web Filter 中校验后台 JWT
     */
    @Override
    public Object authenticate(String authorizationHeader) {
        return tokenVerifier.verify(authorizationHeader);
    }

    /**
     * 使用 Filter 建立的身份校验车辆资源动作
     */
    @Override
    public RbacAuthorizationDecision require(
            String action,
            boolean externalCustomerAllowed
    ) {
        CurrentUser user = JwtAuthenticationContext.requirePrincipal(CurrentUser.class);
        PermissionClient.Decision decision = permissionClient.require(
                user,
                action,
                resourceType(action),
                null
        );
        return new RbacAuthorizationDecision(decision.reason(), user);
    }

    /**
     * 从完整权限编码中提取资源类型
     */
    private String resourceType(String action) {
        int separatorIndex = action.indexOf(':');
        if (separatorIndex <= 0) {
            throw new IllegalArgumentException("权限动作编码必须使用资源:动作格式");
        }
        return action.substring(0, separatorIndex);
    }
}
