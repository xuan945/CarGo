package com.cargo.vehicle.dto;
import java.util.List;
/** 车源分页响应 DTO，不对应数据库表 */
public record VehiclePageResponse<T>(List<T> items, long total, int page, int pageSize) { }
