package com.cargo.vehicle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * 创建二手车草稿请求 DTO
 *
 * 本 DTO 不对应数据库表。VIN 属于敏感车辆标识，不得写入请求日志或公开响应。
 *
 * - organizationId：车源挂载门店或组织节点。
 * - brand、series、model：车辆品牌、车系和车型。
 * - vin：车辆识别码，不能为空。
 * - listedPrice：二手车挂牌价，必须大于零。
 */
public record CreatePreOwnedVehicleRequest(
        @NotNull Long organizationId,
        @NotBlank String brand,
        @NotBlank String series,
        @NotBlank String model,
        @NotBlank String vin,
        @NotNull @Positive BigDecimal listedPrice
) { }
