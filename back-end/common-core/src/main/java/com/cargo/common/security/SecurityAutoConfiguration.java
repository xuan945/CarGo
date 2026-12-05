package com.cargo.common.security;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * 自动创建安全相关 Bean
 *
 * 统一装配四类安全组件：Web Filter 层的 JWT 认证、Controller 层的 RBAC 授权、
 * Service 层的 ABAC 数据范围解析切面，以及同一请求内共享的 ABAC 范围缓存。
 */
@AutoConfiguration
public class SecurityAutoConfiguration {

    /** 创建 Service 层共享的请求级 ABAC 数据范围缓存 */
    @Bean
    public AbacDataScopeCache abacDataScopeCache() {
        return new AbacDataScopeCache();
    }

    /** 创建负责解析并缓存 ABAC 数据范围的 Service 层切面 */
    @Bean
    public AbacDataScopeAspect abacDataScopeAspect(AbacDataScopeCache scopeCache) {
        return new AbacDataScopeAspect(scopeCache);
    }

    /** 使用当前服务的 JWT 认证网关创建统一 Web Filter */
    @Bean
    @ConditionalOnBean(JwtAuthenticationGateway.class)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public JwtAuthenticationFilter jwtAuthenticationFilter(
            JwtAuthenticationGateway authenticationGateway,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver
    ) {
        return new JwtAuthenticationFilter(authenticationGateway, exceptionResolver);
    }

    /** 使用当前服务的 RBAC 授权网关创建 Controller 权限切面 */
    @Bean
    @ConditionalOnBean(RbacAuthorizationGateway.class)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public RbacAuthorizationAspect rbacAuthorizationAspect(
            RbacAuthorizationGateway authorizationGateway
    ) {
        return new RbacAuthorizationAspect(authorizationGateway);
    }
}
