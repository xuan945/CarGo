package com.cargo.common.security;

/**
 * RBAC 接口授权结果
 *
 * - reason：权限中心返回的决策原因，例如 ALLOWED 或 PLATFORM_SUPER_ADMIN。
 * - principal：授权网关完成令牌校验后建立的服务内可信用户对象。
 */
public record RbacAuthorizationDecision(String reason, Object principal) {

    /**
     * 创建不需要区分特殊管理员身份的普通放行结果
     */
    public static RbacAuthorizationDecision allowed() {
        return new RbacAuthorizationDecision("ALLOWED", null);
    }

    /**
     * 创建携带可信用户上下文的普通放行结果
     */
    public static RbacAuthorizationDecision allowed(Object principal) {
        return new RbacAuthorizationDecision("ALLOWED", principal);
    }
}
