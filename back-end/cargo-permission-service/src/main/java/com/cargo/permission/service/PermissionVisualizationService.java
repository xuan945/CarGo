package com.cargo.permission.service;

import com.cargo.permission.dto.PermissionMatrixResponse;
import com.cargo.permission.dto.PermissionPreviewRequest;
import com.cargo.permission.dto.PermissionPreviewResponse;

/** 权限矩阵和 RBAC 决策预览只读查询业务接口 */
public interface PermissionVisualizationService {
    PermissionMatrixResponse getMatrix(long tenantId);
    PermissionPreviewResponse preview(long tenantId, PermissionPreviewRequest request);
}
