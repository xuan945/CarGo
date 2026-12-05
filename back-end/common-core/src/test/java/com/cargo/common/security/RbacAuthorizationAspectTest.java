package com.cargo.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * RBAC 授权切面单元测试
 *
 * 验证标准后台接口、匿名可选接口和管理查询参数三种入口不会发生漏检或误拦截。
 */
class RbacAuthorizationAspectTest {

    /** 测试结束后清理线程绑定请求，避免污染同线程后续用例 */
    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    /**
     * 验证业务服务提供授权网关后自动配置会创建唯一切面
     */
    @Test
    void shouldAutoConfigureAspectWhenGatewayExists() {
        RbacAuthorizationGateway gateway = (action, externalCustomerAllowed) ->
                RbacAuthorizationDecision.allowed();

        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        SecurityAutoConfiguration.class
                ))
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
        bind(request);
        RbacAuthorizationGateway gateway = mock(RbacAuthorizationGateway.class);
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        RbacRequirePermission annotation = annotation("protectedEndpoint");
        when(gateway.require("vehicle:read", false))
                .thenReturn(new RbacAuthorizationDecision("PLATFORM_SUPER_ADMIN", "principal"));
        when(joinPoint.proceed()).thenReturn("ok");

        Object result = new RbacAuthorizationAspect(gateway)
                .authorize(joinPoint, annotation);

        assertEquals("ok", result);
        assertEquals(
                new RbacAuthorizationDecision("PLATFORM_SUPER_ADMIN", "principal"),
                request.getAttribute(RbacAuthorizationContext.DECISION_ATTRIBUTE)
        );
        verify(gateway).require("vehicle:read", false);
        verify(joinPoint).proceed();
    }

    /**
     * 验证匿名访问可选权限接口时直接执行公开逻辑
     */
    @Test
    void shouldSkipOptionalPermissionWithoutAuthorization() throws Throwable {
        MockHttpServletRequest request = new MockHttpServletRequest();
        bind(request);
        RbacAuthorizationGateway gateway = mock(RbacAuthorizationGateway.class);
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.proceed()).thenReturn("public");

        Object result = new RbacAuthorizationAspect(gateway)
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
        bind(request);
        RbacAuthorizationGateway gateway = mock(RbacAuthorizationGateway.class);
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.proceed()).thenReturn("portal");

        Object result = new RbacAuthorizationAspect(gateway)
                .authorize(joinPoint, annotation("parameterEndpoint"));

        assertEquals("portal", result);
        verifyNoInteractions(gateway);
        verify(joinPoint).proceed();
    }

    /**
     * 读取测试夹具方法上的真实权限注解
     */
    private RbacRequirePermission annotation(String methodName) throws NoSuchMethodException {
        return Fixture.class.getDeclaredMethod(methodName).getAnnotation(RbacRequirePermission.class);
    }

    /** 将模拟请求绑定到当前测试线程，模拟真实 Spring MVC 调用环境 */
    private void bind(MockHttpServletRequest request) {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static final class Fixture {
        @RbacRequirePermission("vehicle:read")
        private void protectedEndpoint() { }

        @RbacRequirePermission(value = "vehicle:read", optional = true)
        private void optionalEndpoint() { }

        @RbacRequirePermission(value = "vehicle:read", requestParameter = "organizationId")
        private void parameterEndpoint() { }
    }
}
