package com.cargo.common.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 接口访问审计切面单元测试
 *
 * 验证成功、失败、URI 资源主键提取和关闭成功审计四种行为。
 */
class AuditOperationAspectTest {

    /** 测试结束后清理线程绑定请求，避免影响同线程执行的其他用例 */
    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    /**
     * 验证成功接口使用 URI 变量记录资源主键
     */
    @Test
    void shouldRecordSuccessfulOperationWithPathVariable() throws Throwable {
        MockHttpServletRequest request = request();
        request.setAttribute(
                HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE,
                Map.of("snapshotId", "snapshot-3")
        );
        AuditOperationRecorder recorder = mock(AuditOperationRecorder.class);
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.proceed()).thenReturn("ok");

        Object result = new AuditOperationAspect(recorder)
                .audit(joinPoint, annotation("snapshot"));

        assertEquals("ok", result);
        verify(recorder).record(
                "Bearer token",
                "request-1",
                "SNAPSHOT_VIEWED",
                "schema_scan",
                "snapshot-3",
                true
        );
    }

    /**
     * 验证业务异常被重新抛出并记录失败访问
     */
    @Test
    void shouldRecordFailureAndRethrow() throws Throwable {
        MockHttpServletRequest request = request();
        AuditOperationRecorder recorder = mock(AuditOperationRecorder.class);
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        IllegalStateException failure = new IllegalStateException("failed");
        when(joinPoint.proceed()).thenThrow(failure);

        IllegalStateException result = assertThrows(
                IllegalStateException.class,
                () -> new AuditOperationAspect(recorder)
                        .audit(joinPoint, annotation("snapshot"))
        );

        assertEquals(failure, result);
        verify(recorder).record(
                "Bearer token",
                "request-1",
                "SNAPSHOT_VIEWED",
                "schema_scan",
                "GET /api/v1/modeler/schema-scans/snapshot-3",
                false
        );
    }

    /**
     * 验证仅失败审计的接口成功时不会写入重复领域审计
     */
    @Test
    void shouldSkipSuccessWhenDisabled() throws Throwable {
        MockHttpServletRequest request = request();
        AuditOperationRecorder recorder = mock(AuditOperationRecorder.class);
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.proceed()).thenReturn("ok");

        new AuditOperationAspect(recorder)
                .audit(joinPoint, annotation("domainOperation"));

        verifyNoInteractions(recorder);
    }

    /**
     * 创建带可信请求元数据的测试请求
     */
    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET",
                "/api/v1/modeler/schema-scans/snapshot-3"
        );
        request.addHeader("Authorization", "Bearer token");
        request.addHeader("X-Request-Id", "request-1");
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(request, new MockHttpServletResponse())
        );
        return request;
    }

    /**
     * 读取测试夹具方法上的真实审计注解
     */
    private AuditOperation annotation(String methodName) throws NoSuchMethodException {
        return Fixture.class.getDeclaredMethod(methodName).getAnnotation(AuditOperation.class);
    }

    private static final class Fixture {
        @AuditOperation(
                action = "SNAPSHOT_VIEWED",
                resourceType = "schema_scan",
                resourceIdVariable = "snapshotId"
        )
        private void snapshot() { }

        @AuditOperation(
                action = "DOMAIN_OPERATION_REJECTED",
                resourceType = "domain",
                recordSuccess = false
        )
        private void domainOperation() { }
    }
}
