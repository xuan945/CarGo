package com.cargo.common.observability;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * HTTP 接口访问审计声明
 *
 * 仅用于能够从可信请求上下文稳定推导的访问型审计。涉及实体前后状态、自动任务或
 * 多聚合业务语义的领域审计仍应在 Service 事务内显式写入 Outbox。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditOperation {

    /**
     * 返回稳定的审计动作编码
     * 应使用业务动作而非 HTTP 动词，以便审计检索跨接口保持一致
     */
    String action();

    /**
     * 返回审计资源类型
     * 应与业务建模器和审计索引中登记的资源编码一致
     */
    String resourceType();

    /**
     * 返回用于提取资源主键的 URI 路径变量名称，为空时使用请求方法和路径
     * 仅支持 Spring MVC 已解析的路径变量，避免从未校验的请求体中提取审计标识
     */
    String resourceIdVariable() default "";

    /**
     * 是否记录成功访问
     */
    boolean recordSuccess() default true;

    /**
     * 是否记录失败访问
     */
    boolean recordFailure() default true;
}
