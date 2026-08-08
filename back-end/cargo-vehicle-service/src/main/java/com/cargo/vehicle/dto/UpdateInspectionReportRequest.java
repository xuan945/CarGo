package com.cargo.vehicle.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;

/** 直接覆盖二手车当前检测报告请求 DTO，不创建报告版本 */
public record UpdateInspectionReportRequest(@NotNull JsonNode report, @NotNull Long version) { }
