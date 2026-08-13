package com.cargo.common.observability;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

/**
 * 日志与访问审计自动配置测试
 *
 * 验证所有 Servlet 服务启用请求日志，访问审计仅在服务提供记录器时启用。
 */
class ObservabilityAutoConfigurationTest {

    /**
     * 验证普通 Servlet 服务只创建请求日志切面
     */
    @Test
    void shouldEnableRequestLoggingWithoutAuditRecorder() {
        contextRunner()
                .run(context -> {
                    assertThat(context).hasSingleBean(HttpRequestLoggingAspect.class);
                    assertThat(context).doesNotHaveBean(AuditOperationAspect.class);
                });
    }

    /**
     * 验证实现审计记录边界后同时创建访问审计切面
     */
    @Test
    void shouldEnableAuditAspectWhenRecorderExists() {
        contextRunner()
                .withBean(AuditOperationRecorder.class, () -> (
                        authorizationHeader,
                        requestId,
                        action,
                        resourceType,
                        resourceId,
                        success
                ) -> { })
                .run(context -> assertThat(context)
                        .hasSingleBean(AuditOperationAspect.class));
    }

    /**
     * 创建包含 Servlet 请求响应对象的自动配置测试上下文
     */
    private WebApplicationContextRunner contextRunner() {
        return new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ObservabilityAutoConfiguration.class));
    }
}
