package com.cargo.common.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Service 层 ABAC 数据范围请求缓存
 *
 * 同一请求内的列表范围、目标校验和列级遮蔽共享一次权限中心解析结果。缓存附着在
 * HttpServletRequest 上，请求结束后自动释放；调度任务等非 HTTP 调用不使用缓存。
 */
public class AbacDataScopeCache {
    // 只存放在 Servlet 请求对象中，不使用静态 Map 或 ThreadLocal 避免跨请求泄漏
    private static final String CACHE_ATTRIBUTE = AbacDataScopeCache.class.getName() + ".values";

    /**
     * 按用户、租户、资源和环境组成的稳定键读取或解析 ABAC 数据范围
     */
    public <T> T getOrResolve(String key, Class<T> scopeType, Supplier<T> resolver) {
        // 非 HTTP 场景没有请求边界，直接解析以保证定时任务等调用可用
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return resolver.get();
        }
        Map<String, Object> values = values(request);
        // 类型校验避免不同调用方误用同一缓存键时发生不安全的强制转换
        Object existing = values.get(key);
        if (scopeType.isInstance(existing)) {
            return scopeType.cast(existing);
        }
        T resolved = resolver.get();
        values.put(key, resolved);
        return resolved;
    }

    /**
     * 读取或解析由调用方保证类型稳定的 ABAC 派生结果
     */
    @SuppressWarnings("unchecked")
    public <T> T getOrResolve(String key, Supplier<T> resolver) {
        // 泛型版本由调用方负责键和值类型的一致性，适用于列级遮蔽等派生数据
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return resolver.get();
        }
        Map<String, Object> values = values(request);
        if (values.containsKey(key)) {
            return (T) values.get(key);
        }
        T resolved = resolver.get();
        values.put(key, resolved);
        return resolved;
    }

    /**
     * 获取当前 Servlet 请求，非 HTTP 调用返回 null
     */
    private HttpServletRequest currentRequest() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        return attributes.getRequest();
    }

    /**
     * 获取或创建当前请求的 ABAC 缓存容器
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> values(HttpServletRequest request) {
        Object existing = request.getAttribute(CACHE_ATTRIBUTE);
        if (existing instanceof Map<?, ?> map) {
            // 属性仅由本类创建，转换后的 Map 生命周期等同于当前 HTTP 请求
            return (Map<String, Object>) map;
        }
        Map<String, Object> created = new HashMap<>();
        request.setAttribute(CACHE_ATTRIBUTE, created);
        return created;
    }
}
