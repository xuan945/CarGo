package com.cargo.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Controller 层 RBAC 资源动作校验声明
 *
 * 标记在 Controller 公共方法上，由 RbacAuthorizationAspect 在业务方法执行前读取
 * JWT Filter 已建立的认证身份，并通过服务授权网关完成 Casbin 资源动作校验。
 *
 * 本注解只负责接口级 RBAC，不参与组织树推导、Repository 行级数据范围或响应字段
 * 遮蔽，后三类能力属于 ABAC 处理边界。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RbacRequirePermission {

    /**
     * 业务建模器登记的完整资源动作编码
     * 例如 vehicle:read，不进行动作归并
     */
    String value();

    /**
     * 仅当请求包含指定查询参数时执行校验
     * 用于同时承载消费者公开列表与后台管理列表的接口
     */
    String requestParameter() default "";

    /**
     * Authorization 为空时是否跳过校验
     * 携带令牌时仍执行 RBAC，避免后台账号借公开接口绕过权限限制
     */
    boolean optional() default false;

    /** 是否允许已认证的外部交易用户绕过后台 RBAC */
    boolean externalCustomerAllowed() default false;
}
