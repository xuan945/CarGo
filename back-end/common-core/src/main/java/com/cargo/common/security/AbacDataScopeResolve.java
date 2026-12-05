package com.cargo.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Service 层 ABAC 数据范围解析注解
 *
 * 标记的方法负责从组织服务和权限中心解析一个完整数据范围。统一切面会在当前
 * HTTP 请求内按命名空间、方法签名和调用参数缓存返回值，业务方法无需直接操作
 * 请求级缓存组件。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AbacDataScopeResolve {

    /**
     * 区分服务和资源的稳定缓存命名空间
     * 同一命名空间仍会叠加目标方法签名与实参，避免不同环境条件错误复用范围
     */
    String value();
}
