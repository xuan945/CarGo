package com.cargo.permission.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 内部授权校验接口 POST /internal/authorization/check 的请求 DTO。
 *
 * 由已认证的业务服务构造，不对应数据库表。
 *
 * - userId：当前操作用户 ID。
 * - tenantId：当前用户所属租户 ID。
 * - action：独立动作编码，例如 UPDATE。
 * - resourceType：资源类型，例如 organization。
 * - resourceOrganizationId：兼容旧调用保留的资源组织标识，不参与 RBAC 决策。
 */
public record AuthorizationCheckRequest(
        @NotNull Long userId,
        @NotNull Long tenantId,
        @NotBlank String action,
        @NotBlank String resourceType,
        Long resourceOrganizationId
) { }
