package com.cargo.vehicle.dto;
import java.math.BigDecimal;
/** 门户二手车安全响应 DTO，绝不包含 VIN、成本或完整检测报告 */
public record PublicPreOwnedVehicleResponse(long id,String brand,String series,String model,BigDecimal listedPrice,String conditionSummary) { }
