package com.cargo.vehicle.dto;
import jakarta.validation.constraints.NotBlank; import jakarta.validation.constraints.NotNull; import jakarta.validation.constraints.Positive; import java.math.BigDecimal;
/** 创建新车草稿请求 DTO，不对应数据库表 */
public record CreateVehicleRequest(@NotNull Long organizationId,@NotBlank String brand,@NotBlank String series,@NotBlank String model,@NotNull @Positive BigDecimal listedPrice) { }
