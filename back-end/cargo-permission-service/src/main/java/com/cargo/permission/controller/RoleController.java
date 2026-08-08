package com.cargo.permission.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.permission.dto.CreateRoleRequest;
import com.cargo.permission.dto.UpdateRoleRequest;
import com.cargo.permission.dto.AuditContext;
import com.cargo.permission.entity.PermissionRole;
import com.cargo.permission.service.RoleService;
import com.cargo.permission.service.PermissionGuard;
import com.cargo.permission.token.AccessTokenVerifier;
import com.cargo.permission.token.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 权限中心角色管理 HTTP 接口。
 *
 * 管理端通过 JWT 调用本接口维护当前租户的自定义角色。
 * 本类不接受客户端传入 tenantId，始终使用经签名校验的 token 租户范围。
 */
@RestController
@RequestMapping("/api/v1/roles")
public class RoleController {
    private final RoleService roleService;
    private final AccessTokenVerifier accessTokenVerifier;
    private final PermissionGuard permissionGuard;

    /**
     * 创建角色控制器。
     * Spring 注入角色业务服务和 JWT 校验组件。
     */
    public RoleController(
            RoleService roleService,
            AccessTokenVerifier accessTokenVerifier,
            PermissionGuard permissionGuard
    ) {
        this.roleService = roleService;
        this.accessTokenVerifier = accessTokenVerifier;
        this.permissionGuard = permissionGuard;
    }

    /**
     * 查询当前租户可见角色。
     * 包含平台内置角色和当前租户自定义角色。
     */
    @GetMapping
    public ApiResponse<List<PermissionRole>> getRoles(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        CurrentUser currentUser = accessTokenVerifier.verify(authorizationHeader);
        permissionGuard.requirePermissionAdministrator(currentUser);
        return ApiResponse.success(roleService.getRoles(currentUser.tenantId()), resolveRequestId(requestId));
    }

    /**
     * 创建当前租户自定义角色。
     * 角色编码和范围由角色业务服务校验。
     */
    @PostMapping
    public ApiResponse<PermissionRole> createRole(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody CreateRoleRequest request
    ) {
        CurrentUser currentUser = accessTokenVerifier.verify(authorizationHeader);
        permissionGuard.requirePermissionAdministrator(currentUser);
        String resolvedRequestId = resolveRequestId(requestId);
        PermissionRole role = roleService.createRole(
                currentUser.tenantId(),
                request,
                auditContext(currentUser, resolvedRequestId)
        );
        return ApiResponse.success(role, resolvedRequestId);
    }

    /**
     * 修改当前租户自定义角色。
     * 请求版本必须与数据库版本一致。
     */
    @PatchMapping("/{roleId}")
    public ApiResponse<PermissionRole> updateRole(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long roleId,
            @Valid @RequestBody UpdateRoleRequest request
    ) {
        CurrentUser currentUser = accessTokenVerifier.verify(authorizationHeader);
        permissionGuard.requirePermissionAdministrator(currentUser);
        String resolvedRequestId = resolveRequestId(requestId);
        PermissionRole role = roleService.updateRole(
                currentUser.tenantId(),
                roleId,
                request,
                auditContext(currentUser, resolvedRequestId)
        );
        return ApiResponse.success(role, resolvedRequestId);
    }

    /**
     * 逻辑删除当前租户自定义角色。
     * 平台内置角色由业务层拒绝删除。
     */
    @DeleteMapping("/{roleId}")
    public ApiResponse<Void> deleteRole(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long roleId,
            @RequestParam long version
    ) {
        CurrentUser currentUser = accessTokenVerifier.verify(authorizationHeader);
        permissionGuard.requirePermissionAdministrator(currentUser);
        String resolvedRequestId = resolveRequestId(requestId);
        roleService.deleteRole(
                currentUser.tenantId(),
                roleId,
                version,
                auditContext(currentUser, resolvedRequestId)
        );
        return ApiResponse.success(null, resolvedRequestId);
    }

    /**
     * 生成或复用请求追踪 ID。
     * 网关未传递时生成 UUID，方便错误关联。
     */
    private String resolveRequestId(String requestId) {
        return requestId == null || requestId.isBlank() ? UUID.randomUUID().toString() : requestId;
    }

    /** 构造角色写操作的审计上下文。 */
    private AuditContext auditContext(CurrentUser currentUser, String requestId) {
        return new AuditContext(currentUser.tenantId(), currentUser.userId(), requestId);
    }
}
