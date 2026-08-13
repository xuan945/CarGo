package com.cargo.common.security;

/**
 * 业务服务 RBAC 授权适配边界
 *
 * 通用切面不依赖任何服务私有的 JWT 或权限客户端类型。每个接入服务通过本接口
 * 验证 Authorization 请求头，并将用户、租户和动作提交给权限中心。
 */
public interface RbacAuthorizationGateway {

    /**
     * 校验当前后台用户是否拥有指定资源动作
     */
    RbacAuthorizationDecision require(
            String authorizationHeader,
            String action,
            boolean externalCustomerAllowed
    );
}
