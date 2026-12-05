package com.cargo.permission.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.observability.AuditOperation;
import com.cargo.common.security.RbacRequirePermission;
import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.permission.dto.PermissionPair;
import com.cargo.permission.dto.AuthorizationCheckRequest;
import com.cargo.permission.dto.AuthorizationCheckResponse;
import com.cargo.permission.dto.CurrentPermissionCheckRequest;
import com.cargo.permission.dto.LeadAssigneePermissionRequest;
import com.cargo.permission.dto.LeadAssigneePermissionResponse;
import com.cargo.permission.service.AuthorizationService;
import com.cargo.permission.service.PermissionConfigurationService;
import com.cargo.permission.token.AccessTokenVerifier;
import com.cargo.permission.token.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import com.cargo.common.exception.BusinessException;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户 RBAC 资源动作矩阵 HTTP 接口
 *
 * 只接收平台登记的资源编码和独立动作编码，不允许编辑 Casbin 表达式
 */
@RestController
@RequestMapping("/api/v1/permissions")
public class PermissionPolicyController {
    private final PermissionConfigurationService service;
    private final AccessTokenVerifier verifier;
    private final AuthorizationService authorizationService;

    /** 创建租户 RBAC 策略控制器 */
    public PermissionPolicyController(PermissionConfigurationService service, AccessTokenVerifier verifier,
                                      AuthorizationService authorizationService) {
        this.service=service; this.verifier=verifier; this.authorizationService=authorizationService;
    }

    /**
     * 为前端路由和菜单提供当前用户的只读权限摘要。
     * 仅允许校验 token 中的当前用户，不接受客户端传入用户或租户标识。
     */
    @PostMapping("/me/check")
    public ApiResponse<AuthorizationCheckResponse> checkCurrentPermission(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value="X-Request-Id",required=false) String requestId,
            @Valid @RequestBody CurrentPermissionCheckRequest request
    ) {
        CurrentUser user=verifier.verify(authorization);
        String permissionCode=request.permissionCode().trim();
        int separator=permissionCode.indexOf(':');
        if (separator<=0 || separator==permissionCode.length()-1) {
            throw new IllegalArgumentException("权限编码必须使用资源:动作格式");
        }
        String resourceType=permissionCode.substring(0,separator);
        return ApiResponse.success(authorizationService.check(new AuthorizationCheckRequest(
                user.userId(),user.tenantId(),permissionCode,resourceType,request.organizationId()
        )),resolve(requestId));
    }

    /**
     * 返回当前组织范围内线索负责人候选人的跟进权限与角色展示信息。
     * 调用人本身必须拥有销售线索分配权限，避免将其他租户成员的角色摘要暴露给普通用户。
     */
    @PostMapping("/lead-assignees")
    public ApiResponse<List<LeadAssigneePermissionResponse>> leadAssigneePermissions(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value="X-Request-Id",required=false) String requestId,
            @Valid @RequestBody LeadAssigneePermissionRequest request
    ) {
        CurrentUser user=verifier.verify(authorization);
        AuthorizationCheckResponse mayAssign = checkLeadPermission(
                user.userId(), user.tenantId(), "assign", request.organizationId());
        if (!mayAssign.allowed()) {
            throw new BusinessException("POLICY_DENIED", "当前用户没有分配销售线索的权限", HttpStatus.FORBIDDEN);
        }
        List<LeadAssigneePermissionResponse> result=request.userIds().stream().distinct().map(userId -> {
            AuthorizationCheckResponse decision = checkLeadPermission(
                    userId, user.tenantId(), "follow", request.organizationId());
            return new LeadAssigneePermissionResponse(
                    userId,
                    decision.allowed(),
                    service.getCurrentUserRoles(user.tenantId(),userId)
            );
        }).toList();
        return ApiResponse.success(result,resolve(requestId));
    }

    /** 使用 sales_lead 资源编码校验线索候选人分配和跟进权限。 */
    private AuthorizationCheckResponse checkLeadPermission(long userId, long tenantId, String action, long organizationId) {
        return authorizationService.check(new AuthorizationCheckRequest(
                userId, tenantId, "sales_lead:" + action, "sales_lead", organizationId));
    }

    /** 获取租户可选平台资源、动作和 ABAC 元数据 */
    @GetMapping("/catalog")
    @RbacRequirePermission("permission:admin")
    @AuditOperation(action = "PERMISSION_CATALOG_VIEWED", resourceType = "permission")
    public ApiResponse<?> getCatalog(@RequestHeader("Authorization") String authorization,
                                     @RequestHeader(value="X-Request-Id",required=false) String requestId) {
        return ApiResponse.success(service.getModel(), resolve(requestId));
    }

    /** 获取一个角色当前的资源动作权限 */
    @GetMapping("/roles/{roleId}")
    @RbacRequirePermission("permission:admin")
    @AuditOperation(
            action = "ROLE_PERMISSION_VIEWED",
            resourceType = "role_permission",
            resourceIdVariable = "roleId"
    )
    public ApiResponse<List<PermissionPair>> getRolePermissions(@RequestHeader("Authorization") String authorization,
                                                                @RequestHeader(value="X-Request-Id",required=false) String requestId,
                                                                @PathVariable long roleId) {
        CurrentUser user=RbacAuthorizationContext.requirePrincipal(CurrentUser.class);
        return ApiResponse.success(service.getRolePermissions(user.tenantId(),roleId),resolve(requestId));
    }

    /** 覆盖保存一个角色的资源动作权限 */
    @PutMapping("/roles/{roleId}")
    @RbacRequirePermission("permission:admin")
    @AuditOperation(
            action = "ROLE_PERMISSION_REPLACED",
            resourceType = "role_permission",
            resourceIdVariable = "roleId"
    )
    public ApiResponse<Void> saveRolePermissions(@RequestHeader("Authorization") String authorization,
                                                 @RequestHeader(value="X-Request-Id",required=false) String requestId,
                                                 @PathVariable long roleId,@RequestBody List<PermissionPair> request) {
        CurrentUser user = RbacAuthorizationContext.requirePrincipal(CurrentUser.class);
        service.replaceRolePermissions(user.tenantId(), roleId, request);
        return ApiResponse.success(null, resolve(requestId));
    }

    /** 解析请求追踪 ID */
    private String resolve(String requestId) {
        return requestId == null || requestId.isBlank()
                ? UUID.randomUUID().toString()
                : requestId;
    }
}
