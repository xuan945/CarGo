package com.cargo.permission.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 平台业务建模器完整配置 DTO
 *
 * 本 DTO 不对应单张数据库表，用于直接维护资源、动作、API 映射和 ABAC 元数据
 */
public record PermissionModelDocument(
        List<@Valid Action> actions,
        List<@Valid Resource> resources,
        List<@Valid Entity> entities
) {
    public record Action(@NotBlank String actionCode, @NotBlank String name, String description, @NotBlank String status) { }
    public record Resource(@NotBlank String resourceType, @NotBlank String name, @NotBlank String ownerService,
                           String description, boolean abacProtected, @NotBlank String status,
                           List<@NotBlank String> actionCodes) { }
    public record Entity(Long id, @NotBlank String resourceType, @NotBlank String ownerService,
                         @NotBlank String schemaName, @NotBlank String tableName, @NotBlank String primaryKeyField,
                         @NotBlank String tenantField, String organizationField, List<String> userFields,
                         boolean tenantVisible, @NotBlank String status, List<@Valid Field> fields) { }
    public record Field(Long id, @NotBlank String fieldName, @NotBlank String dataType, String columnComment,
                        boolean primaryKey, boolean indexed, boolean sensitive, @NotBlank String defaultMaskStrategy,
                        boolean tenantVisible) { }
}
