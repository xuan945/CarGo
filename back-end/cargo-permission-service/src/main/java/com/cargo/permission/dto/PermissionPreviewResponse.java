package com.cargo.permission.dto;

import java.util.List;

/**
 * 权限预览响应 DTO
 *
 * - allowed、reason：jCasbin 最终决策及原因码。
 * - roleIds：当前用户在租户内的有效角色。
 * - fieldMasks：该资源默认必须掩码的字段编码。
 * - explanationPath：命中或拒绝决策的可解释关系路径，不包含 Cypher。
 */
public record PermissionPreviewResponse(
        boolean allowed,
        String reason,
        List<Long> roleIds,
        List<String> fieldMasks,
        List<String> explanationPath
) { }
