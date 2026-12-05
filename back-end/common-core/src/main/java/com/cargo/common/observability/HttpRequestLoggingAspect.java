package com.cargo.common.observability;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.concurrent.TimeUnit;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * REST 请求结构化日志切面
 *
 * 统一记录服务名、请求方法、路径、状态、耗时和 requestId。切面不记录请求参数、请求体、响应体、Authorization、Cookie 或其他可能包含敏感数据的内容。
 */
@Aspect
@Order(Ordered.HIGHEST_PRECEDENCE)
public class HttpRequestLoggingAspect {
    private static final Logger LOGGER = LoggerFactory.getLogger(HttpRequestLoggingAspect.class);

    /**
     * 记录 Controller 请求的完成状态与执行耗时
     */
    @Around("within(@org.springframework.web.bind.annotation.RestController *)")
    public Object log(ProceedingJoinPoint joinPoint) throws Throwable {
        ServletRequestAttributes attributes = currentRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        HttpServletResponse response = attributes.getResponse();

        // 使用单调时钟计算耗时，避免系统时间被校准时产生负数或跳变
        long startedAt = System.nanoTime();
        String requestId = RequestTraceContext.resolve(request);
        try {
            Object result = joinPoint.proceed();
            LOGGER.info(
                    "HTTP request completed: method={}, path={}, status={}, durationMs={}, requestId={}",
                    request.getMethod(),
                    request.getRequestURI(),
                    resolveStatus(result, response),
                    elapsedMilliseconds(startedAt),
                    requestId
            );
            return result;
        } catch (Throwable throwable) {
            LOGGER.warn(
                    "HTTP request failed: method={}, path={}, durationMs={}, requestId={}, exception={}",
                    request.getMethod(),
                    request.getRequestURI(),
                    elapsedMilliseconds(startedAt),
                    requestId,
                    throwable.getClass().getSimpleName()
            );
            throw throwable;
        }
    }

    /**
     * 将单调时钟耗时转换为毫秒
     */
    private long elapsedMilliseconds(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    /**
     * 优先使用 Controller 返回的 ResponseEntity 状态，否则读取当前 Servlet 响应状态
     */
    private int resolveStatus(Object result, HttpServletResponse response) {
        if (result instanceof ResponseEntity<?> responseEntity) {
            return responseEntity.getStatusCode().value();
        }
        return response == null ? HttpServletResponse.SC_OK : response.getStatus();
    }

    /**
     * 获取当前 Servlet 请求上下文
     * 该切面只拦截 Controller，缺少上下文表示调用方式不符合 Web 执行边界
     */
    private ServletRequestAttributes currentRequestAttributes() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes;
        }
        throw new IllegalStateException("当前线程缺少 Servlet 请求上下文");
    }
}
