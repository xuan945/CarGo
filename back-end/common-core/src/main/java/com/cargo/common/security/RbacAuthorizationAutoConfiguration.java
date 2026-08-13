package com.cargo.common.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * RBAC 切面自动配置
 *
 * 只有业务服务声明 RbacAuthorizationGateway 后才创建切面，公开门户和未接入的
 * 内部服务不会因为公共模块依赖而意外启用后台权限拦截。
 */
@AutoConfiguration
public class RbacAuthorizationAutoConfiguration {

    /**
     * 使用当前服务的授权网关创建统一接口切面
     */
    @Bean
    @ConditionalOnBean(RbacAuthorizationGateway.class)
    public RbacAuthorizationAspect rbacAuthorizationAspect(
            HttpServletRequest request,
            RbacAuthorizationGateway authorizationGateway
    ) {
        return new RbacAuthorizationAspect(request, authorizationGateway);
    }
}
