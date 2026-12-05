package com.cargo.common.security;

import java.util.Arrays;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;

/**
 * Service 层 ABAC 数据范围解析切面
 *
 * 只拦截显式标记的公共 Scope Resolver 方法。切面负责请求级缓存，不负责目标行
 * 校验、SQL 拼装或字段遮蔽，后三项仍由业务 Service 和 Repository 显式完成。
 */
@Aspect
public class AbacDataScopeAspect {
    private final AbacDataScopeCache scopeCache;

    /**
     * 创建 ABAC 数据范围解析切面
     */
    public AbacDataScopeAspect(AbacDataScopeCache scopeCache) {
        this.scopeCache = scopeCache;
    }

    /**
     * 解析并缓存当前请求的 ABAC 数据范围
     */
    @Around("@annotation(abacDataScopeResolve)")
    public Object resolve(
            ProceedingJoinPoint joinPoint,
            AbacDataScopeResolve abacDataScopeResolve
    ) {
        // 命名空间、方法签名和参数共同区分同一请求中的不同资源与环境范围
        String cacheKey = abacDataScopeResolve.value()
                + ":" + joinPoint.getSignature().toLongString()
                + ":" + Arrays.deepHashCode(joinPoint.getArgs());
        return scopeCache.getOrResolve(cacheKey, () -> proceed(joinPoint));
    }

    /**
     * 执行真实 Scope Resolver，并保留业务运行时异常
     */
    private Object proceed(ProceedingJoinPoint joinPoint) {
        try {
            return joinPoint.proceed();
        } catch (RuntimeException exception) {
            throw exception;
        } catch (Throwable throwable) {
            // 受检异常不应穿透 AOP 代理签名，统一包装后仍保留原始原因
            throw new IllegalStateException("ABAC 数据范围解析失败", throwable);
        }
    }
}
