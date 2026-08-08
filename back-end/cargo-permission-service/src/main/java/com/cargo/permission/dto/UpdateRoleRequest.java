package com.cargo.permission.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 修改租户自定义角色的请求 DTO。
 *
 * 用于权限中心角色配置接口，不对应数据库表，角色编码不允许在此修改。
 *
 * - name：角色名称，为 null 时保持不变。
 * - description：角色说明，为 null 时保持不变。
 * - scopeType：数据范围类型，为 null 时保持不变。枚举值：TENANT、ORGANIZATION。
 * - status：角色状态，为 null 时保持不变。枚举值：ACTIVE、DISABLED。
 * - version：当前角色版本，用于乐观锁。
 */
public record UpdateRoleRequest(
        @Size(max = 128) String name,
        @Size(max = 512) String description,
        String scopeType,
        String status,
        @NotNull Long version
) { }
