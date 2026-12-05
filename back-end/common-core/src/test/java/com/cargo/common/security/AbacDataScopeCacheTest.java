package com.cargo.common.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * ABAC 数据范围请求缓存单元测试
 *
 * 验证同一 HTTP 请求、同一缓存键只执行一次权限中心解析。
 */
class AbacDataScopeCacheTest {

    /**
     * 清除测试线程中的请求上下文
     */
    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    /**
     * 验证重复读取复用第一次解析结果
     */
    @Test
    void shouldResolveScopeOnlyOncePerRequest() {
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest())
        );
        AtomicInteger resolutions = new AtomicInteger();
        AbacDataScopeCache cache = new AbacDataScopeCache();

        String first = cache.getOrResolve(
                "tenant:1:user:2:vehicle",
                String.class,
                () -> "scope-" + resolutions.incrementAndGet()
        );
        String second = cache.getOrResolve(
                "tenant:1:user:2:vehicle",
                String.class,
                () -> "scope-" + resolutions.incrementAndGet()
        );

        assertEquals("scope-1", first);
        assertEquals(first, second);
        assertEquals(1, resolutions.get());
    }
}
