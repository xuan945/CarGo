package com.cargo.permission.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * POST /api/v1/modeler/schema-scans/{scanId}/confirm 的请求 DTO
 *
 * 前端在临时扫描结果上编辑字段敏感级别后提交。该 DTO 不对应数据库表。
 *
 * - tables：用户确认的全部表和字段，不能为空。
 * - sensitivityLevel：NO_MASKING（无需遮蔽）、PARTIAL_MASKING（部分遮蔽）或 FULL_MASKING（全部遮蔽）。
 */
public record SaveSchemaSnapshotRequest(
        @NotBlank String defaultSensitivityLevel,
        @NotEmpty List<@Valid Table> tables
) {
    /** 单张已确认表的字段集合 */
    public record Table(@NotBlank String tableName, boolean rowRuleVisible, boolean columnRuleVisible,
                        @NotEmpty List<@Valid Field> fields) { }

    /** 已确认字段及其敏感级别 */
    public record Field(@NotBlank String fieldName, @NotBlank String sensitivityLevel) { }
}
