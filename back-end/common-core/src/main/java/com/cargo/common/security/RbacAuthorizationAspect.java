package com.cargo.common.security;

import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 后台接口 RBAC 授权切面
 *
 * 在带有 RbacRequirePermission 的 Controller 方法执行前读取 Filter 建立的认证上下文，
 * 并交给当前业务服务提供的授权网关完成 Casbin 校验。切面不解析业务参数，
 * 因为组织树和数据归属只参与 ABAC，不参与 RBAC 动作判断。
 */
@Aspect
public class RbacAuthorizationAspect {
    // 服务私有网关负责将身份、当前租户和资源动作提交给权限中心
    private final RbacAuthorizationGateway authorizationGateway;

    /**
     * 创建 RBAC 授权切面
     */
    public RbacAuthorizationAspect(RbacAuthorizationGateway authorizationGateway) {
        this.authorizationGateway = authorizationGateway;
    }

    /**
     * 在目标接口执行前完成动作授权，校验通过后继续原始调用
     */
    @Around("@annotation(requiredPermission)")
    public Object authorize(
            ProceedingJoinPoint joinPoint,
            RbacRequirePermission requiredPermission
    ) throws Throwable {
        HttpServletRequest request = currentRequest();

        // 仅检查认证头是否存在，避免重复解析 JWT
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

        // 网关失败会终止 Controller 调用；成功决策供后续 ABAC 识别特殊管理员身份
        RbacAuthorizationDecision decision = authorizationGateway.require(
                requiredPermission.value(),
                requiredPermission.externalCustomerAllowed()
        );
        request.setAttribute(RbacAuthorizationContext.DECISION_ATTRIBUTE, decision);
        return joinPoint.proceed();
    }

    /**
     * 获取当前 Controller 调用绑定的 Servlet 请求
     * 单例切面不持有请求对象，避免并发请求之间共享可变 Web 状态
     */
    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        throw new IllegalStateException("当前线程缺少 Servlet 请求上下文");
    }
}
