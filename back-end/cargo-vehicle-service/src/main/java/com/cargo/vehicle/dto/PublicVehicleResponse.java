package com.cargo.vehicle.dto;
import java.math.BigDecimal;
/** 门户新车安全响应 DTO，不包含租户内部字段 */
public record PublicVehicleResponse(long id,String brand,String series,String model,BigDecimal listedPrice) { }
