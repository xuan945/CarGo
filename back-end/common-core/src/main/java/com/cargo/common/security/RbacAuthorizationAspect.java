package com.cargo.common.security;

import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;

/**
 * 后台接口 RBAC 授权切面
 *
 * 在带有 RequirePermission 的 Controller 方法执行前读取 Authorization 请求头，
 * 并交给当前业务服务提供的授权网关完成 JWT 和 Casbin 校验。切面不解析业务参数，
 * 因为组织树和数据归属只参与 ABAC，不参与 RBAC 动作判断。
 */
@Aspect
public class RbacAuthorizationAspect {
    private final HttpServletRequest request;
    private final RbacAuthorizationGateway authorizationGateway;

    /**
     * 创建 RBAC 授权切面
     */
    public RbacAuthorizationAspect(
            HttpServletRequest request,
            RbacAuthorizationGateway authorizationGateway
    ) {
        this.request = request;
        this.authorizationGateway = authorizationGateway;
    }

    /**
     * 在目标接口执行前完成动作授权，校验通过后继续原始调用
     */
    @Around("@annotation(requiredPermission)")
    public Object authorize(
            ProceedingJoinPoint joinPoint,
            RequirePermission requiredPermission
    ) throws Throwable {
        String authorizationHeader = request.getHeader("Authorization");

        // 门户与管理端复用同一路径时，只在管理查询参数存在时进入 RBAC
        String requestParameter = requiredPermission.requestParameter();
        if (!requestParameter.isBlank() && request.getParameter(requestParameter) == null) {
            return joinPoint.proceed();
        }

        // 公开详情允许匿名访问，携带后台令牌时才校验管理动作
        if (requiredPermission.optional()
                && (authorizationHeader == null || authorizationHeader.isBlank())) {
            return joinPoint.proceed();
        }

        RbacAuthorizationDecision decision = authorizationGateway.require(
                authorizationHeader,
                requiredPermission.value(),
                requiredPermission.externalCustomerAllowed()
        );
        request.setAttribute(RbacAuthorizationContext.DECISION_ATTRIBUTE, decision);
        return joinPoint.proceed();
    }
}
