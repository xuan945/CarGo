package com.cargo.vehicle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** 创建二手车草稿请求 DTO，不对应数据库表，VIN 不会记录日志或直接返回 */
public record CreatePreOwnedVehicleRequest(@NotNull Long organizationId, @NotBlank String brand, @NotBlank String series, @NotBlank String model, @NotBlank String vin, @NotNull @Positive BigDecimal listedPrice) { }
