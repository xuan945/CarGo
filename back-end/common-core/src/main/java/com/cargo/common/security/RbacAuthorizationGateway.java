package com.cargo.common.security;

/**
 * 业务服务 RBAC 鉴权
 *
 * 通用切面不依赖任何服务私有的身份或权限客户端类型。JWT 已由 Web Filter 校验，
 * 每个接入服务通过本接口读取认证上下文并将用户、租户和动作提交给权限中心。
 */
public interface RbacAuthorizationGateway {

    /**
     * 校验当前后台用户是否拥有指定资源动作
     * action 使用 resource:action 形式的实际接口权限码，不进行动作归并
     */
    RbacAuthorizationDecision require(
            String action,
            boolean externalCustomerAllowed
    );
}
