package com.cargo.common.observability;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;

/**
 * 当前 HTTP 请求追踪上下文
 *
 * 在调用方未传 X-Request-Id 时生成一次并保存在请求属性中，供日志、访问审计和
 * 后续公共组件复用，避免同一请求出现多个互不关联的追踪 ID。
 */
public final class RequestTraceContext {
    private static final String REQUEST_ID_ATTRIBUTE =
            RequestTraceContext.class.getName() + ".requestId";

    private RequestTraceContext() { }

    /**
     * 读取或生成当前请求唯一追踪 ID
     */
    public static String resolve(HttpServletRequest request) {
        Object existing = request.getAttribute(REQUEST_ID_ATTRIBUTE);
        if (existing instanceof String requestId && !requestId.isBlank()) {
            return requestId;
        }

        String requestId = request.getHeader("X-Request-Id");
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }
        request.setAttribute(REQUEST_ID_ATTRIBUTE, requestId);
        return requestId;
    }
}
