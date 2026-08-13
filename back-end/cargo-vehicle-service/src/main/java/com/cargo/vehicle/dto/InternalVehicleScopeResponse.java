package com.cargo.vehicle.dto;

/**
 * 受信服务查询车辆业务归属的响应 DTO
 *
 * 本 DTO 不对应数据库表。
 *
 * - vehicleId：新车或二手车车源主键。
 * - tenantId：车源所属租户主键。
 * - organizationId：车源挂载的组织节点主键。
 */
public record InternalVehicleScopeResponse(
        long vehicleId,
        long tenantId,
        long organizationId
) { }
