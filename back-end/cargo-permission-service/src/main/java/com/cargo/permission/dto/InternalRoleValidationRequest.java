package com.cargo.permission.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import java.util.List;

/**
 * 受信内部角色有效性校验请求 DTO
 *
 * 用于 POST /internal/roles/validate，不对应数据库表。
 *
 * - tenantId：角色使用方所属租户。
 * - roleIds：需要校验的角色 ID 列表。
 */
public record InternalRoleValidationRequest(
        @Positive long tenantId,
        @NotEmpty List<@Positive Long> roleIds
) { }
