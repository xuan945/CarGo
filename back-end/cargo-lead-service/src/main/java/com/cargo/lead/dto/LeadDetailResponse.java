package com.cargo.lead.dto;

import java.time.Instant;

/**
 * 管理端线索详情 DTO
 *
 * 本 DTO 不对应数据库表，联系方式按负责人或门店管理权限展示。
 *
 * - vehicleType：关联车源类型，NEW 表示新车，PRE_OWNED 表示二手车。
 * - canAssign：当前查看者是否具备当前门店的线索分配权限。
 */
public record LeadDetailResponse(
        long id,
        long vehicleId,
        String vehicleType,
        long organizationId,
        String leadType,
        String contactName,
        String mobile,
        String status,
        Long assigneeUserId,
        boolean canAssign,
        Instant appointmentAt,
        long version
) { }
