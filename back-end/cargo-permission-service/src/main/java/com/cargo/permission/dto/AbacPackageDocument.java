package com.cargo.permission.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 租户 ABAC 权限包 DTO
 *
 * 本 DTO 聚合权限包、行规则、列规则和绑定，不对应单张数据库表
 */
public record AbacPackageDocument(
        Long id, @NotBlank String code, @NotBlank String name, String description, @NotBlank String schemaSnapshotId,
        @NotBlank String status, long version, List<@Valid RowRule> rowRules,
        List<@Valid ColumnRule> columnRules, List<@Valid Binding> bindings
) {
    public record RowRule(@NotNull Long entityId, @NotBlank String parentMode,
                          @NotBlank String selfMode, @NotBlank String childMode,
                          String ownershipField) { }
    public record ColumnRule(@NotNull Long entityId, boolean trustedNetworkOnly,
                             List<@Valid TimeRange> timeRanges, boolean pcOnly,
                             boolean chromiumBrowserOnly) { }
    public record TimeRange(@NotBlank String start, @NotBlank String end) { }
    public record Binding(@NotBlank String subjectType, @NotNull Long subjectId) { }
}
