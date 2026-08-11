package com.cargo.permission.controller;

import com.cargo.common.exception.BusinessException;
import com.cargo.permission.config.PermissionProperties;
import com.cargo.permission.dto.AuthorizationCheckRequest;
import com.cargo.permission.dto.AuthorizationCheckResponse;
import com.cargo.permission.service.AuthorizationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.cargo.permission.dto.PlatformSuperAdminCheckResponse;
import com.cargo.permission.dto.TenantSuperAdminCheckRequest;
import com.cargo.permission.dto.TenantSuperAdminCheckResponse;
import com.cargo.permission.repository.PermissionConfigurationRepository;

/**
 * 供业务服务调用的内部授权校验接口。
 *
 * 只返回是否允许，不接受浏览器直接调用，也不在此处写入业务数据或权限策略。
 */
@RestController
@RequestMapping("/internal/authorization")
public class InternalAuthorizationController {
    private final PermissionProperties permissionProperties;
    private final AuthorizationService authorizationService;
    private final PermissionConfigurationRepository configurationRepository;

    /**
     * 创建内部授权控制器。
     * Spring 注入内部服务令牌配置和授权决策服务。
     */
    public InternalAuthorizationController(
            PermissionProperties permissionProperties,
            AuthorizationService authorizationService,
            PermissionConfigurationRepository configurationRepository
    ) {
        this.permissionProperties = permissionProperties;
        this.authorizationService = authorizationService;
        this.configurationRepository = configurationRepository;
    }

    /**
     * 判断账号是否为配置的平台超级管理员。
     * 租户开通接口只允许这一固定平台身份调用，不能被普通 Casbin 策略授予。
     */
    @PostMapping("/platform-super-admins/check")
    public PlatformSuperAdminCheckResponse checkPlatformSuperAdmin(
            @RequestHeader("X-Internal-Token") String internalToken,
            @RequestBody Long userId
    ) {
        verifyInternalToken(internalToken);
        boolean allowed = userId != null && (configurationRepository.countPlatformAdministrator(userId) > 0
                || (permissionProperties.platformSuperAdminUserIds() != null
                && permissionProperties.platformSuperAdminUserIds().contains(userId)));
        return new PlatformSuperAdminCheckResponse(allowed);
    }

    /** 返回部署配置中的平台超级管理员账号，用于新租户初始化成员关系 */
    @GetMapping("/platform-super-admins")
    public Set<Long> listPlatformSuperAdmins(@RequestHeader("X-Internal-Token") String internalToken) {
        verifyInternalToken(internalToken);
        return permissionProperties.platformSuperAdminUserIds() == null
                ? Set.of()
                : Set.copyOf(permissionProperties.platformSuperAdminUserIds());
    }

    /**
     * 返回目标组织内可自动承接销售线索的用户
     * 候选人必须同时是有效组织成员，并通过角色拥有 sales_lead:assign 授权
     */
    @GetMapping("/lead-assignees")
    public List<Long> listLeadAssignees(
            @RequestHeader("X-Internal-Token") String internalToken,
            @RequestParam long tenantId,
            @RequestParam long organizationId
    ) {
        verifyInternalToken(internalToken);
        return authorizationService.findLeadAssigneeUserIds(tenantId, organizationId);
    }

    /** 查询租户超级管理员角色绑定状态，供认证响应提供真实前端身份标识。 */
    @PostMapping("/tenant-super-admins/check")
    public TenantSuperAdminCheckResponse checkTenantSuperAdmin(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody TenantSuperAdminCheckRequest request
    ) {
        verifyInternalToken(internalToken);
        return new TenantSuperAdminCheckResponse(
                configurationRepository.countTenantAdministrator(request.tenantId(), request.userId()) > 0
        );
    }

    /** 供组织服务管理成员时复用权限配置器的固定管理员边界。 */
    @PostMapping("/permission-administrators/check")
    public TenantSuperAdminCheckResponse checkPermissionAdministrator(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody TenantSuperAdminCheckRequest request
    ) {
        verifyInternalToken(internalToken);
        boolean platformAdmin = configurationRepository.countPlatformAdministrator(request.userId()) > 0
                || (permissionProperties.platformSuperAdminUserIds() != null
                && permissionProperties.platformSuperAdminUserIds().contains(request.userId()));
        return new TenantSuperAdminCheckResponse(platformAdmin
                || configurationRepository.countTenantAdministrator(request.tenantId(), request.userId()) > 0);
    }

    /**
     * 校验一个业务操作是否被当前权限策略允许。
     * 调用方必须携带受信服务共享令牌。
     */
    @PostMapping("/check")
    public AuthorizationCheckResponse check(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody AuthorizationCheckRequest request
    ) {
        // 仅允许可信后端服务发起授权决策请求
        verifyInternalToken(internalToken);
        return authorizationService.check(request);
    }

    /**
     * 校验内部服务令牌。
     * 未配置或不匹配时拒绝调用。
     */
    private void verifyInternalToken(String internalToken) {
        String configuredToken = permissionProperties.internalToken();
        boolean tokenMatches = configuredToken != null
                && !configuredToken.isBlank()
                && configuredToken.equals(internalToken);
        if (!tokenMatches) {
            throw new BusinessException("INTERNAL_ACCESS_DENIED", "内部服务身份校验失败", HttpStatus.FORBIDDEN);
        }
    }
}
