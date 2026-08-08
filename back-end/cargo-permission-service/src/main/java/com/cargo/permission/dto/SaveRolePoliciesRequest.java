package com.cargo.permission.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 保存角色权限矩阵接口 PUT /api/v1/permissions/roles/{id} 的请求 DTO。
 *
 * 使用完整规则列表覆盖角色现有策略，本 DTO 不对应数据库表。
 *
 * - version：角色当前版本，用于乐观锁。
 * - rules：完整权限规则列表；空列表表示撤销该角色全部策略。
 */
public record SaveRolePoliciesRequest(
        @NotNull Long version,
        List<@Valid PermissionRuleRequest> rules
) { }
