package com.cargo.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 后台接口 RBAC 动作声明
 *
 * 标记在 Controller 公共方法上，由统一切面在业务方法执行前完成身份认证和
 * Casbin 资源动作校验。注解只负责接口级 RBAC，不替代 Repository 行级范围
 * 或响应字段遮蔽等 ABAC 处理。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    /**
     * 返回业务建模器登记的完整资源动作编码
     */
    String value();

    /**
     * 指定仅在请求包含某个查询参数时执行校验，用于同时承载门户与管理列表的接口
     */
    String requestParameter() default "";

    /**
     * 指定 Authorization 为空时跳过校验，用于同时承载公开与后台详情的接口
     */
    boolean optional() default false;

    /**
     * 是否允许已认证的外部交易用户绕过后台 RBAC
     */
    boolean externalCustomerAllowed() default false;
}
