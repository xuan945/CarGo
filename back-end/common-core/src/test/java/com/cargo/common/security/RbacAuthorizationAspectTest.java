package com.cargo.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * RBAC 授权切面单元测试
 *
 * 验证标准后台接口、匿名可选接口和管理查询参数三种入口不会发生漏检或误拦截。
 */
class RbacAuthorizationAspectTest {

    /**
     * 验证业务服务提供授权网关后自动配置会创建唯一切面
     */
    @Test
    void shouldAutoConfigureAspectWhenGatewayExists() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RbacAuthorizationGateway gateway = (header, action, externalCustomerAllowed) ->
                RbacAuthorizationDecision.allowed();

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        RbacAuthorizationAutoConfiguration.class
                ))
                .withBean(jakarta.servlet.http.HttpServletRequest.class, () -> request)
                .withBean(RbacAuthorizationGateway.class, () -> gateway)
                .run(context -> assertThat(context)
                        .hasSingleBean(RbacAuthorizationAspect.class));
    }

    /**
     * 验证标准后台接口先校验动作再执行目标方法
     */
    @Test
    void shouldAuthorizeProtectedMethodBeforeProceeding() throws Throwable {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token");
        RbacAuthorizationGateway gateway = mock(RbacAuthorizationGateway.class);
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        RequirePermission annotation = annotation("protectedEndpoint");
        when(gateway.require("Bearer token", "vehicle:read", false))
                .thenReturn(new RbacAuthorizationDecision("PLATFORM_SUPER_ADMIN", "principal"));
        when(joinPoint.proceed()).thenReturn("ok");

        Object result = new RbacAuthorizationAspect(request, gateway)
                .authorize(joinPoint, annotation);

        assertEquals("ok", result);
        assertEquals(
                new RbacAuthorizationDecision("PLATFORM_SUPER_ADMIN", "principal"),
                request.getAttribute(RbacAuthorizationContext.DECISION_ATTRIBUTE)
        );
        verify(gateway).require("Bearer token", "vehicle:read", false);
        verify(joinPoint).proceed();
    }

    /**
     * 验证匿名访问可选权限接口时直接执行公开逻辑
     */
    @Test
    void shouldSkipOptionalPermissionWithoutAuthorization() throws Throwable {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RbacAuthorizationGateway gateway = mock(RbacAuthorizationGateway.class);
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.proceed()).thenReturn("public");

        Object result = new RbacAuthorizationAspect(request, gateway)
                .authorize(joinPoint, annotation("optionalEndpoint"));

        assertEquals("public", result);
        verifyNoInteractions(gateway);
        verify(joinPoint).proceed();
    }

    /**
     * 验证门户列表未携带管理查询参数时不会触发后台 RBAC
     */
    @Test
    void shouldSkipPermissionWhenManagementParameterIsAbsent() throws Throwable {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RbacAuthorizationGateway gateway = mock(RbacAuthorizationGateway.class);
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.proceed()).thenReturn("portal");

        Object result = new RbacAuthorizationAspect(request, gateway)
                .authorize(joinPoint, annotation("parameterEndpoint"));

        assertEquals("portal", result);
        verifyNoInteractions(gateway);
        verify(joinPoint).proceed();
    }

    /**
     * 读取测试夹具方法上的真实权限注解
     */
    private RequirePermission annotation(String methodName) throws NoSuchMethodException {
        return Fixture.class.getDeclaredMethod(methodName).getAnnotation(RequirePermission.class);
    }

    private static final class Fixture {
        @RequirePermission("vehicle:read")
        private void protectedEndpoint() { }

        @RequirePermission(value = "vehicle:read", optional = true)
        private void optionalEndpoint() { }

        @RequirePermission(value = "vehicle:read", requestParameter = "organizationId")
        private void parameterEndpoint() { }
    }
}
