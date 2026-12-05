package com.cargo.common.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * ABAC 数据范围解析切面单元测试
 *
 * 验证同一请求的相同 Resolver 调用只执行一次真实权限解析。
 */
class AbacDataScopeAspectTest {

    /** 清除测试线程请求上下文。 */
    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    /** 验证切面缓存相同 Resolver 调用。 */
    @Test
    void shouldCacheResolvedScopeWithinRequest() throws Throwable {
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest())
        );
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        Signature signature = mock(Signature.class);
        Method method = Fixture.class.getDeclaredMethod("resolve", long.class);
        AbacDataScopeResolve annotation = method.getAnnotation(AbacDataScopeResolve.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.toLongString()).thenReturn("Fixture.resolve(long)");
        when(joinPoint.getArgs()).thenReturn(new Object[]{1L});
        when(joinPoint.proceed()).thenReturn("scope");
        AbacDataScopeAspect aspect = new AbacDataScopeAspect(new AbacDataScopeCache());

        assertEquals("scope", aspect.resolve(joinPoint, annotation));
        assertEquals("scope", aspect.resolve(joinPoint, annotation));

        verify(joinPoint, times(1)).proceed();
    }

    private static final class Fixture {
        @AbacDataScopeResolve("test:vehicle")
        private String resolve(long userId) {
            return String.valueOf(userId);
        }
    }
}
