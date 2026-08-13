package com.cargo.permission.service;

import com.cargo.permission.dto.CreateRoleRequest;
import com.cargo.permission.dto.UpdateRoleRequest;
import com.cargo.permission.entity.PermissionRole;
import java.util.List;
import com.cargo.permission.dto.SaveRolePoliciesRequest;
import com.cargo.permission.dto.AuditContext;

/**
 * 权限角色管理业务接口。
 *
 * 定义权限中心唯一写入角色数据的创建、查询、修改和删除能力。
 */
public interface RoleService {
    List<PermissionRole> getRoles(long tenantId);
    PermissionRole createRole(long tenantId, CreateRoleRequest request, AuditContext auditContext);
    PermissionRole updateRole(
            long tenantId,
            long roleId,
            UpdateRoleRequest request,
            AuditContext auditContext
    );
    void deleteRole(long tenantId, long roleId, long version, AuditContext auditContext);
    void saveRolePolicies(
            long tenantId,
            long roleId,
            SaveRolePoliciesRequest request,
            AuditContext auditContext
    );
    boolean areRolesAssignable(long tenantId, List<Long> roleIds);

    long getPlatformTenantSuperAdministratorRoleId();
}
