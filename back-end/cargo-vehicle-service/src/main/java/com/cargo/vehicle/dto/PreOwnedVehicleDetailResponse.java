package com.cargo.vehicle.dto;
import java.math.BigDecimal;
/** 管理端二手车详情安全 DTO，不包含 vin_hash。 */
public record PreOwnedVehicleDetailResponse(long id,long tenantId,long organizationId,String brand,String series,String model,String vin,BigDecimal listedPrice,BigDecimal acquisitionCost,String conditionSummary,String inspectionReportJson,String status,long version) { }
