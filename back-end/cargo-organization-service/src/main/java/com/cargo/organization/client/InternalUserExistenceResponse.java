package com.cargo.organization.client;

/**
 * 认证服务内部账号查询接口的响应 DTO。
 *
 * 此 DTO 是远程响应副本，不对应组织服务数据库表。
 *
 * - exists：账号是否存在且归属请求租户。
 * - tenantId：账号所属租户；不存在或跨租户时为 null。
 * - active：账号是否处于 ACTIVE 状态。
 */
public record InternalUserExistenceResponse(
        Boolean exists,
        Long tenantId,
        Boolean active
) { }
