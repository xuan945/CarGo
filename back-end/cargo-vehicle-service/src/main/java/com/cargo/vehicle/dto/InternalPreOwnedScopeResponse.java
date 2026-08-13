package com.cargo.vehicle.dto;

/**
 * 受信服务查询二手车拍卖归属的响应 DTO
 *
 * 本 DTO 不对应数据库表。
 *
 * - preOwnedVehicleId：二手车车源主键。
 * - tenantId：车源所属租户主键。
 * - organizationId：车源挂载的组织节点主键。
 */
public record InternalPreOwnedScopeResponse(
        long preOwnedVehicleId,
        long tenantId,
        long organizationId
) { }
