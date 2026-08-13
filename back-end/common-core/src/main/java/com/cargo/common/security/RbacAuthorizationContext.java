package com.cargo.common.security;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * 当前 HTTP 请求的 RBAC 决策上下文
 *
 * 切面将权限中心返回的决策原因保存在请求属性中，后续 ABAC 服务可识别平台超级
 * 管理员等特殊放行身份，而不需要再次执行同一项 RBAC 网络调用。
 */
public final class RbacAuthorizationContext {
    static final String DECISION_ATTRIBUTE = RbacAuthorizationContext.class.getName() + ".decision";

    private RbacAuthorizationContext() { }

    /**
     * 判断当前接口是否由平台超级管理员白名单放行
     */
    public static boolean isPlatformSuperAdmin() {
        RbacAuthorizationDecision decision = decision();
        return decision != null
                && "PLATFORM_SUPER_ADMIN".equals(decision.reason());
    }

    /**
     * 返回授权切面已校验的服务内用户上下文
     */
    public static <T> T requirePrincipal(Class<T> principalType) {
        RbacAuthorizationDecision decision = decision();
        if (decision == null || !principalType.isInstance(decision.principal())) {
            throw new IllegalStateException("当前请求缺少已认证用户上下文");
        }
        return principalType.cast(decision.principal());
    }

    /**
     * 返回授权切面建立的可空服务内用户上下文
     */
    public static <T> T principalOrNull(Class<T> principalType) {
        RbacAuthorizationDecision decision = decision();
        return decision != null && principalType.isInstance(decision.principal())
                ? principalType.cast(decision.principal())
                : null;
    }

    /**
     * 读取当前请求的完整 RBAC 决策
     */
    private static RbacAuthorizationDecision decision() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return null;
        }
        Object value = attributes.getAttribute(
                DECISION_ATTRIBUTE,
                RequestAttributes.SCOPE_REQUEST
        );
        return value instanceof RbacAuthorizationDecision decision ? decision : null;
    }
}
