package com.cargo.permission.dto;

import java.util.List;

/** 权限矩阵接口响应 DTO，不对应数据库表。 */
public record PermissionMatrixResponse(List<RoleMatrix> roles) {
    /** 单个角色及其当前生效策略列表。 */
    public record RoleMatrix(long roleId, String code, String name, String scopeType, List<Policy> policies) { }
    /** 可视化表格的一行资源、动作和范围策略。 */
    public record Policy(String resourceType, String action, String scope) { }
}
