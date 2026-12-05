package com.cargo.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Web 容器 JWT 认证过滤器
 *
 * 每个 HTTP 请求最多解析一次 Authorization 请求头。未携带令牌的公开请求继续进入Controller；
 * 受保护接口由后续 RBAC AOP 检查认证上下文。携带无效令牌时立即返回统一认证错误，不允许降级为匿名身份。
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter implements Ordered {
    private final JwtAuthenticationGateway authenticationGateway;
    private final HandlerExceptionResolver exceptionResolver;

    public JwtAuthenticationFilter(
            JwtAuthenticationGateway authenticationGateway,
            HandlerExceptionResolver exceptionResolver
    ) {
        this.authenticationGateway = authenticationGateway;
        this.exceptionResolver = exceptionResolver;
    }

    /**
     * 校验请求中的可选 Bearer JWT，并将可信身份写入请求上下文
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        // 缺少令牌不在 Filter 阶段拒绝，公开接口和后续 RBAC 注解各自决定访问要求
        String authorizationHeader = request.getHeader("Authorization");
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            // 成功后仅在请求属性保存可信对象，请求结束后自动回收
            // 传入 jwt 各服务自行实习自己的鉴权逻辑
            Object principal = authenticationGateway.authenticate(authorizationHeader);
            request.setAttribute(JwtAuthenticationContext.PRINCIPAL_ATTRIBUTE, principal);
            filterChain.doFilter(request, response);
        } catch (Exception exception) {
            // 不继续调用过滤器链，防止无效令牌被当作匿名请求访问受保护接口
            exceptionResolver.resolveException(request, response, null, exception);
        }
    }

    /**
     * 在 Spring MVC 分发和 RBAC AOP 前建立认证上下文
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }
}
