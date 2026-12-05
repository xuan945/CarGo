package com.cargo.vehicle.dto;

import java.math.BigDecimal;

/**
 * 管理端二手车详情响应 DTO
 *
 * 本 DTO 不对应数据库表，不包含 vinHash。VIN、挂牌价、收车成本及检测报告仍须在
 * Service 输出边界应用 ABAC 列级遮蔽后才能返回。
 */
public record PreOwnedVehicleDetailResponse(
        long id,
        long tenantId,
        long organizationId,
        String brand,
        String series,
        String model,
        String vin,
        BigDecimal listedPrice,
        BigDecimal acquisitionCost,
        String conditionSummary,
        String inspectionReportJson,
        String status,
        long version
) { }
