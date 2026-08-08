package com.cargo.organization.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 移动组织接口 PATCH /api/v1/organizations/{id}/parent 的请求 DTO。
 *
 * 调整组织父节点并重算自身及下级路径。本 DTO 不对应数据库表。
 *
 * - parentId：目标父组织 ID；null 表示移动为根组织。
 * - version：当前组织版本，必须与数据库一致。
 */
public record MoveOrganizationRequest(Long parentId, @NotNull(message = "version不能为空") Long version) { }
