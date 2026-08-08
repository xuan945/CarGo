package com.cargo.permission.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 租户敏感字段独立快照 DTO
 *
 * 页面首次读取时基于业务建模器最新版本生成默认值，保存后返回租户自己的最新版本
 */
public record TenantSensitiveFieldDocument(
        Long id,
        int version,
        @NotBlank String sourceSnapshotId,
        List<@Valid Entity> entities
) {
    public record Entity(
            @NotNull Long entityId,
            @NotBlank String resourceType,
            @NotBlank String tableName,
            List<@Valid Field> fields
    ) { }

    public record Field(
            @NotNull Long fieldId,
            @NotBlank String fieldName,
            @NotBlank String maskStrategy
    ) { }
}
