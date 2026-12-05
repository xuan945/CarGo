package com.cargo.common.observability;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

/**
 * HTTP 接口访问审计切面
 *
 * 切面只提取请求头、路径和 URI 变量，不读取请求体、响应体、密码、令牌内容或业务
 * 实体。审计写入失败只记录服务日志，不改变原业务接口的成功或失败结果。
 */
@Aspect
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuditOperationAspect {
    private static final Logger LOGGER = LoggerFactory.getLogger(AuditOperationAspect.class);
    private static final int MAX_RESOURCE_ID_LENGTH = 128;

    private final AuditOperationRecorder recorder;

    /**
     * 创建接口访问审计切面
     */
    public AuditOperationAspect(AuditOperationRecorder recorder) {
        this.recorder = recorder;
    }

    /**
     * 在接口执行后记录成功或失败结果
     */
    @Around("@annotation(operation)")
    public Object audit(ProceedingJoinPoint joinPoint, AuditOperation operation) throws Throwable {
        try {
            Object result = joinPoint.proceed();
            // 仅在注解声明需要记录成功访问时发出审计，避免高频公开读取造成噪声
            if (operation.recordSuccess()) {
                record(operation, true);
            }
            return result;
        } catch (Throwable throwable) {
            // 失败路径与原异常解耦，审计故障不改变接口已有的失败语义
            if (operation.recordFailure()) {
                record(operation, false);
            }
            throw throwable;
        }
    }

    /**
     * 提取安全请求元数据并交给当前服务的审计记录器
     */
    private void record(AuditOperation operation, boolean success) {
        HttpServletRequest request = null;
        try {
            request = currentRequest();
            recorder.record(
                    request.getHeader("Authorization"),
                    RequestTraceContext.resolve(request),
                    operation.action(),
                    operation.resourceType(),
                    resolveResourceId(operation.resourceIdVariable()),
                    success
            );
        } catch (RuntimeException exception) {
            // 访问型审计属于旁路能力，记录失败不能覆盖原业务结果
            LOGGER.error(
                    "HTTP audit recording failed: action={}, method={}, path={}",
                    operation.action(),
                    request == null ? "UNKNOWN" : request.getMethod(),
                    request == null ? "UNKNOWN" : request.getRequestURI(),
                    exception
            );
        }
    }

    /**
     * 优先读取可信 URI 模板变量，没有指定变量时使用方法和请求路径
     */
    private String resolveResourceId(String variableName) {
        HttpServletRequest request = currentRequest();
        String resourceId = null;
        // 从 request 中获取参数
        if (variableName != null && !variableName.isBlank()) {
            Object attribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
            if (attribute instanceof Map<?, ?> variables) {
                Object value = variables.get(variableName);
                resourceId = value == null ? null : String.valueOf(value);
            }
        }
        // 缺少资源主键的集合接口以方法和路径作为可检索的操作对象
        if (resourceId == null || resourceId.isBlank()) {
            resourceId = request.getMethod() + " " + request.getRequestURI();
        }
        // 截断前不改写正常资源标识，确保常用主键能精确检索
        return resourceId.length() <= MAX_RESOURCE_ID_LENGTH
                ? resourceId
                : resourceId.substring(0, MAX_RESOURCE_ID_LENGTH);
    }

    /**
     * 获取当前 Controller 调用绑定的 Servlet 请求
     * 不保存请求对象，避免单例切面意外持有跨请求状态
     */
    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        throw new IllegalStateException("当前线程缺少 Servlet 请求上下文");
    }
}
