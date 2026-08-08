package com.cargo.auth.controller;

import java.util.UUID;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 请求追踪 ID 获取工具
 * 优先读取网关传入的 X-Request-Id；若客户端直接访问认证服务且未传递该
 * 请求头，则生成 UUID。控制器将它写入统一响应，供问题排查使用。
 */
final class RequestIdHolder {

    /**
     * 禁止创建工具类实例。
     * 本类仅提供静态请求 ID 获取方法。
     */
    private RequestIdHolder() { }

    /**
     * 获取当前请求的追踪 ID。
     * 优先透传网关请求头；没有请求头时生成 UUID。
     */
    static String get() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return UUID.randomUUID().toString();
        }

        String value = attributes.getRequest().getHeader("X-Request-Id");
        if (value == null || value.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return value;
    }
}
