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
     * principal 为空时，后续代码不得调用 requirePrincipal 获取业务用户
     */
    public static RbacAuthorizationDecision allowed() {
        return new RbacAuthorizationDecision("ALLOWED", null);
    }

    /**
     * 创建携带可信用户上下文的普通放行结果
     * 身份对象仅在当前请求使用，不得序列化到响应、日志或消息队列
     */
    public static RbacAuthorizationDecision allowed(Object principal) {
        return new RbacAuthorizationDecision("ALLOWED", principal);
    }
}
