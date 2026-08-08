package com.cargo.permission.service.impl;

import com.cargo.permission.dto.AuthorizationCheckRequest;
import com.cargo.permission.dto.AuthorizationCheckResponse;
import com.cargo.permission.dto.PermissionMatrixResponse;
import com.cargo.permission.dto.PermissionPreviewRequest;
import com.cargo.permission.dto.PermissionPreviewResponse;
import com.cargo.permission.repository.PermissionConfigurationRepository;
import com.cargo.permission.service.AuthorizationService;
import com.cargo.permission.service.PermissionConfigurationService;
import com.cargo.permission.service.PermissionVisualizationService;
import com.cargo.permission.service.RoleService;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 新版 RBAC 权限矩阵与决策预览实现
 *
 * 只展示角色、资源和独立动作，不构建关系图或授权关系解释路径
 */
@Service
public class PermissionVisualizationServiceImpl implements PermissionVisualizationService {
    private final RoleService roleService;
    private final PermissionConfigurationService configurationService;
    private final PermissionConfigurationRepository repository;
    private final AuthorizationService authorizationService;

    /** 创建新版权限可视化服务 */
    public PermissionVisualizationServiceImpl(RoleService roleService,
                                              PermissionConfigurationService configurationService,
                                              PermissionConfigurationRepository repository,
                                              AuthorizationService authorizationService) {
        this.roleService=roleService; this.configurationService=configurationService;
        this.repository=repository; this.authorizationService=authorizationService;
    }

    /** 返回租户角色的资源动作矩阵 */
    @Override public PermissionMatrixResponse getMatrix(long tenantId) {
        List<PermissionMatrixResponse.RoleMatrix> roles=roleService.getRoles(tenantId).stream().map(role ->
                new PermissionMatrixResponse.RoleMatrix(role.getId(),role.getCode(),role.getName(),role.getScopeType(),
                        configurationService.getRolePermissions(tenantId,role.getId()).stream().map(permission ->
                                new PermissionMatrixResponse.Policy(permission.resourceType(),permission.actionCode(),"API")).toList())).toList();
        return new PermissionMatrixResponse(roles);
    }

    /** 预览一个用户的 RBAC 入口决策 */
    @Override public PermissionPreviewResponse preview(long tenantId, PermissionPreviewRequest request) {
        AuthorizationCheckResponse decision=authorizationService.check(new AuthorizationCheckRequest(request.userId(),tenantId,
                request.action(),request.resourceType(),request.organizationId()));
        List<Long> roleIds=repository.findRoleBindings(tenantId).stream().filter(binding -> binding.userId()==request.userId())
                .map(binding -> binding.roleId()).distinct().toList();
        List<String> masks=configurationService.getModel().entities().stream().filter(entity -> entity.resourceType().equalsIgnoreCase(request.resourceType()))
                .flatMap(entity -> entity.fields().stream()).filter(field -> !"NONE".equals(field.defaultMaskStrategy()))
                .map(field -> field.fieldName()+":"+field.defaultMaskStrategy()).toList();
        return new PermissionPreviewResponse(decision.allowed(),decision.reason(),roleIds,masks,List.of());
    }
}
