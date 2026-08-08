package com.cargo.permission.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 创建租户自定义角色的请求 DTO。
 *
 * 用于权限中心角色配置接口，不对应数据库表。
 *
 * - code：租户内唯一角色编码，最长 64 字符，创建后不可修改。
 * - name：角色名称，最长 128 字符。
 * - description：角色说明，最长 512 字符。
 * - scopeType：数据范围类型。枚举值：TENANT、ORGANIZATION。
 */
public record CreateRoleRequest(
        @NotBlank @Size(max = 64) String code,
        @NotBlank @Size(max = 128) String name,
        @Size(max = 512) String description,
        @NotBlank String scopeType
) { }
