package com.cargo.auth.dto;

/**
 * 内部账号验证接口 GET /internal/users/{id}/existence 的响应 DTO。
 *
 * 仅供受信业务服务确认账号是否可加入组织，不对应数据库表，也不包含密码或手机号。
 *
 * - exists：账号是否存在且未逻辑删除。
 * - tenantId：账号所属租户 ID；账号不存在时为 null。
 * - active：账号状态是否为 ACTIVE；账号不存在时为 false。
 */
public record InternalUserExistenceResponse(
        Boolean exists,
        Long tenantId,
        Boolean active
) { }
