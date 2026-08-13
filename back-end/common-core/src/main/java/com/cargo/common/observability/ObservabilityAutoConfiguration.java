package com.cargo.common.observability;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;

/**
 * HTTP 日志与访问审计自动配置
 *
 * Servlet 服务默认启用安全请求日志；只有服务实现 AuditOperationRecorder 时才启用
 * 访问审计切面。
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ObservabilityAutoConfiguration {

    /**
     * 创建统一 REST 请求日志切面
     */
    @Bean
    public HttpRequestLoggingAspect httpRequestLoggingAspect(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        return new HttpRequestLoggingAspect(request, response);
    }

    /**
     * 在当前服务提供审计记录器后创建访问审计切面
     */
    @Bean
    @ConditionalOnBean(AuditOperationRecorder.class)
    public AuditOperationAspect auditOperationAspect(
            HttpServletRequest request,
            AuditOperationRecorder recorder
    ) {
        return new AuditOperationAspect(request, recorder);
    }
}
