package com.cargo.vehicle.dto;
import jakarta.validation.constraints.Positive; import java.math.BigDecimal;
/** 更新新车草稿请求 DTO，未传字段保持原值 */
public record UpdateVehicleRequest(String brand,String series,String model,@Positive BigDecimal listedPrice,Long version) { }
