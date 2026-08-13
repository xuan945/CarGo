package com.cargo.permission.dto;

/**
 * 租户角色资源动作授权 DTO
 *
 * 本 DTO 不对应数据库表。
 *
 * - resourceType：业务建模器登记的资源编码。
 * - actionCode：该资源关联的独立动作编码。
 */
public record PermissionPair(String resourceType, String actionCode) { }
