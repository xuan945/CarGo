package com.cargo.lead.dto;

import java.time.Instant;

/**
 * 线索操作响应 DTO
 *
 * 本 DTO 不对应数据库表，不返回任何联系方式。
 *
 * - vehicleType：关联车源类型，NEW 表示新车，PRE_OWNED 表示二手车。
 */
public record LeadResponse(
        long id,
        long vehicleId,
        String vehicleType,
        long organizationId,
        String leadType,
        String status,
        Long assigneeUserId,
        Instant appointmentAt,
        long version
) { }
