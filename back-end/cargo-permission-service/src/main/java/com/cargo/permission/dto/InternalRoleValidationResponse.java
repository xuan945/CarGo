package com.cargo.permission.dto;

/**
 * 受信内部角色有效性校验响应 DTO
 *
 * 本 DTO 不对应数据库表。
 *
 * - valid：全部角色是否存在、启用且可用于指定租户。
 */
public record InternalRoleValidationResponse(boolean valid) { }
