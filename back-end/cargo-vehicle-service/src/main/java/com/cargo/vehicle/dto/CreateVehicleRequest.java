package com.cargo.vehicle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * 创建新车草稿请求 DTO
 *
 * 本 DTO 不对应数据库表。
 *
 * - organizationId：车源挂载门店或组织节点，不能为空。
 * - brand：车辆品牌，不能为空。
 * - series：车辆车系，不能为空。
 * - model：具体车型，不能为空。
 * - listedPrice：挂牌价，必须大于零。
 */
public record CreateVehicleRequest(
        @NotNull Long organizationId,
        @NotBlank String brand,
        @NotBlank String series,
        @NotBlank String model,
        @NotNull @Positive BigDecimal listedPrice
) { }
