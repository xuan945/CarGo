package com.cargo.lead.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * 匿名询价或试驾预约请求 DTO
 *
 * 本 DTO 不对应数据库表，车源归属由服务端按已发布车源复核。
 *
 * - vehicleId：已发布车源主键。
 * - vehicleType：车源类型，仅 NEW 或 PRE_OWNED。
 * - leadType：线索类型，仅 INQUIRY 或 TEST_DRIVE。
 * - contactName：联系人姓名，仅用于加密保存。
 * - mobile：联系人手机号，仅用于加密保存和去重哈希。
 * - appointmentAt：试驾预约时间，INQUIRY 时可以为空。
 */
public record CreateLeadRequest(
        @NotNull @Positive Long vehicleId,
        @NotBlank String vehicleType,
        @NotBlank String leadType,
        @NotBlank @Size(max = 100) String contactName,
        @NotBlank @Pattern(regexp = "^[0-9+ -]{7,24}$") String mobile,
        @Future Instant appointmentAt
) { }
