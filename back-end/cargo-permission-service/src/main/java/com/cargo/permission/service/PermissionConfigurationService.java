package com.cargo.permission.service;

import com.cargo.permission.dto.AbacPackageDocument;
import com.cargo.permission.dto.AbacResolveRequest;
import com.cargo.permission.dto.AbacResolveResponse;
import com.cargo.permission.dto.PermissionModelDocument;
import com.cargo.permission.dto.RoleBindingRequest;
import com.cargo.permission.dto.RoleBindingResponse;
import com.cargo.permission.dto.CurrentUserRoleResponse;
import com.cargo.permission.dto.CreatePlatformRoleRequest;
import com.cargo.permission.dto.UpdatePlatformRoleRequest;
import com.cargo.permission.dto.TenantSensitiveFieldDocument;
import com.cargo.permission.entity.PermissionRole;
import com.cargo.permission.repository.PermissionConfigurationRepository.PermissionPair;
import java.util.List;

/** 新版业务建模器与租户权限配置业务接口 */
public interface PermissionConfigurationService {
    PermissionModelDocument getModel();
    List<PermissionRole> getPlatformRoles();
    PermissionRole createPlatformRole(CreatePlatformRoleRequest request);
    PermissionRole updatePlatformRole(long roleId, UpdatePlatformRoleRequest request);
    PermissionModelDocument replaceModel(PermissionModelDocument document);
    List<RoleBindingResponse> getBindings(long tenantId);
    List<CurrentUserRoleResponse> getCurrentUserRoles(long tenantId, long userId);
    RoleBindingResponse createBinding(long tenantId, RoleBindingRequest request);
    void deleteBinding(long tenantId, long bindingId);
    List<PermissionPair> getRolePermissions(long tenantId, long roleId);
    void replaceRolePermissions(long tenantId, long roleId, List<PermissionPair> permissions);
    List<AbacPackageDocument> getPackages(long tenantId);
    AbacPackageDocument savePackage(long tenantId, AbacPackageDocument document);
    void deletePackage(long tenantId, long packageId);
    TenantSensitiveFieldDocument getSensitiveFields(long tenantId);
    TenantSensitiveFieldDocument getLatestPlatformSensitiveFields();
    TenantSensitiveFieldDocument pullLatestPlatformSensitiveFields(long tenantId);
    TenantSensitiveFieldDocument saveSensitiveFields(long tenantId, long userId,
                                                      TenantSensitiveFieldDocument document);
    AbacResolveResponse resolve(AbacResolveRequest request);
}
