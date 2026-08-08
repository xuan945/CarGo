package com.cargo.permission.controller;

import com.cargo.common.exception.BusinessException;
import com.cargo.permission.config.PermissionProperties;
import com.cargo.permission.dto.InternalRoleValidationRequest;
import com.cargo.permission.dto.InternalRoleValidationResponse;
import com.cargo.permission.dto.PlatformTenantAdministratorBindingRequest;
import com.cargo.permission.service.RoleService;
import com.cargo.permission.service.PlatformTenantAdministratorPermissionService;
import com.cargo.permission.repository.PermissionRoleRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 权限角色受信内部接口控制器
 *
 * 为业务服务提供只读角色有效性校验，不开放角色写入能力。
 */
@RestController
@RequestMapping("/internal/roles")
public class InternalRoleController {
    private final RoleService roleService;
    private final PermissionProperties permissionProperties;
    private final PermissionRoleRepository roleRepository;
    private final PlatformTenantAdministratorPermissionService platformTenantAdministratorPermissionService;

    /**
     * 创建角色内部接口控制器
     */
    public InternalRoleController(
            RoleService roleService,
            PermissionProperties permissionProperties,
            PermissionRoleRepository roleRepository,
            PlatformTenantAdministratorPermissionService platformTenantAdministratorPermissionService
    ) {
        this.roleService = roleService;
        this.permissionProperties = permissionProperties;
        this.roleRepository = roleRepository;
        this.platformTenantAdministratorPermissionService = platformTenantAdministratorPermissionService;
    }

    /** 返回平台维护的租户超级管理员角色，不为单个租户创建角色记录。 */
    @PostMapping("/platform-tenant-super-admin")
    public long getPlatformTenantSuperAdmin(@RequestHeader("X-Internal-Token") String internalToken) {
        verifyInternalToken(internalToken);
        return roleRepository.findActivePlatformRoleByCode("TENANT_SUPER_ADMIN")
                .orElseThrow(() -> new BusinessException("PLATFORM_ROLE_NOT_FOUND", "平台级租户管理员角色未配置", HttpStatus.CONFLICT))
                .getId();
    }

    /** 为新租户初始化平台级租户管理员全量权限并同步绑定根组织成员。 */
    @PostMapping("/platform-tenant-super-admin/permissions")
    public long initializePlatformTenantSuperAdminPermissions(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody PlatformTenantAdministratorBindingRequest request
    ) {
        verifyInternalToken(internalToken);
        return platformTenantAdministratorPermissionService.initializeAndBind(
                request.tenantId(),
                request.userId(),
                request.organizationId()
        );
    }

    /**
     * 批量校验角色是否可分配给指定租户成员
     */
    @PostMapping("/validate")
    public InternalRoleValidationResponse validate(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody InternalRoleValidationRequest request
    ) {
        verifyInternalToken(internalToken);
        return new InternalRoleValidationResponse(
                roleService.areRolesAssignable(request.tenantId(), request.roleIds())
        );
    }

    /**
     * 校验调用方是否持有权限中心内部服务令牌
     */
    private void verifyInternalToken(String internalToken) {
        String configuredToken = permissionProperties.internalToken();
        boolean valid = configuredToken != null
                && !configuredToken.isBlank()
                && configuredToken.equals(internalToken);
        if (!valid) {
            throw new BusinessException("INTERNAL_ACCESS_DENIED", "内部服务身份校验失败", HttpStatus.FORBIDDEN);
        }
    }
}
