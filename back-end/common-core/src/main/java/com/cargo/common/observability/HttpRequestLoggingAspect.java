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

/**
 * REST 请求结构化日志切面
 *
 * 统一记录服务名、请求方法、路径、状态、耗时和 requestId。切面不记录请求参数、
 * 请求体、响应体、Authorization、Cookie 或其他可能包含敏感数据的内容。
 */
@Aspect
@Order(Ordered.HIGHEST_PRECEDENCE)
public class HttpRequestLoggingAspect {
    private static final Logger LOGGER = LoggerFactory.getLogger(HttpRequestLoggingAspect.class);

    private final HttpServletRequest request;
    private final HttpServletResponse response;

    /**
     * 创建 REST 请求日志切面
     */
    public HttpRequestLoggingAspect(HttpServletRequest request, HttpServletResponse response) {
        this.request = request;
        this.response = response;
    }

    /**
     * 记录 Controller 请求的完成状态与执行耗时
     */
    @Around("within(@org.springframework.web.bind.annotation.RestController *)")
    public Object log(ProceedingJoinPoint joinPoint) throws Throwable {
        long startedAt = System.nanoTime();
        String requestId = RequestTraceContext.resolve(request);
        try {
            Object result = joinPoint.proceed();
            LOGGER.info(
                    "HTTP request completed: method={}, path={}, status={}, durationMs={}, requestId={}",
                    request.getMethod(),
                    request.getRequestURI(),
                    resolveStatus(result),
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
    private int resolveStatus(Object result) {
        if (result instanceof ResponseEntity<?> responseEntity) {
            return responseEntity.getStatusCode().value();
        }
        return response.getStatus();
    }
}
