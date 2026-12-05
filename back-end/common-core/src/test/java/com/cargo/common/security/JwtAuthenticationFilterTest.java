package com.cargo.common.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * JWT 认证过滤器单元测试
 *
 * 验证匿名请求不触发令牌解析，Bearer 请求只解析一次并建立可信请求身份。
 */
class JwtAuthenticationFilterTest {

    /**
     * 验证匿名请求直接进入后续过滤链
     */
    @Test
    void shouldAllowAnonymousRequestWithoutAuthentication() throws Exception {
        JwtAuthenticationGateway gateway = mock(JwtAuthenticationGateway.class);
        HandlerExceptionResolver resolver = mock(HandlerExceptionResolver.class);
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        new JwtAuthenticationFilter(gateway, resolver).doFilter(request, response, chain);

        verifyNoInteractions(gateway, resolver);
        verify(chain).doFilter(request, response);
    }

    /**
     * 验证 Bearer 请求只校验一次并将身份写入请求属性
     */
    @Test
    void shouldAuthenticateBearerTokenBeforeController() throws Exception {
        JwtAuthenticationGateway gateway = mock(JwtAuthenticationGateway.class);
        HandlerExceptionResolver resolver = mock(HandlerExceptionResolver.class);
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader("Authorization", "Bearer token");
        when(gateway.authenticate("Bearer token")).thenReturn("principal");

        new JwtAuthenticationFilter(gateway, resolver).doFilter(request, response, chain);

        assertEquals("principal", request.getAttribute(JwtAuthenticationContext.PRINCIPAL_ATTRIBUTE));
        verify(gateway).authenticate("Bearer token");
        verify(chain).doFilter(request, response);
        verifyNoInteractions(resolver);
    }
}
