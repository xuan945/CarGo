package com.cargo.permission.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 角色权限规则配置项 DTO。
 *
 * 用于角色策略保存兼容接口，不对应数据库表，会被转换为 role_permission 记录
 *
 * - resourceType：资源类型，例如 organization、vehicle。
 * - action：允许的操作，例如 organization:update。
 * - scope：数据范围。枚举值：TENANT、组织 ID 字符串。
 */
public record PermissionRuleRequest(
        @NotBlank String resourceType,
        @NotBlank String action,
        @NotBlank String scope
) { }
