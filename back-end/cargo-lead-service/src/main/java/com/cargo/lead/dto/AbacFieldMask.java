package com.cargo.lead.dto;

/**
 * 权限中心返回的线索字段遮蔽指令 DTO
 *
 * 本 DTO 不对应数据库表。
 *
 * - fieldName：需要处理的线索字段名。
 * - maskStrategy：NONE 无需遮蔽、PARTIAL_MASK 部分遮蔽或 FULL_MASK 全部遮蔽。
 */
public record AbacFieldMask(
        String fieldName,
        String maskStrategy
) { }
