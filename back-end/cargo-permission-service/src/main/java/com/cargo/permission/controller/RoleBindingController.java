package com.cargo.permission.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.permission.dto.RoleBindingRequest;
import com.cargo.permission.dto.RoleBindingResponse;
import com.cargo.permission.service.PermissionConfigurationService;
import com.cargo.permission.service.PermissionGuard;
import com.cargo.permission.token.AccessTokenVerifier;
import com.cargo.permission.token.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户用户组织角色绑定 HTTP 接口
 *
 * 角色绑定由权限服务独立保存，不再读写组织服务的成员角色表
 */
@RestController
@RequestMapping("/api/v1/role-bindings")
public class RoleBindingController {
    private final PermissionConfigurationService service;
    private final AccessTokenVerifier verifier;
    private final PermissionGuard guard;

    /** 创建角色绑定控制器 */
    public RoleBindingController(PermissionConfigurationService service, AccessTokenVerifier verifier,
                                 PermissionGuard guard) { this.service=service; this.verifier=verifier; this.guard=guard; }

    /** 查询当前租户全部角色绑定 */
    @GetMapping
    public ApiResponse<List<RoleBindingResponse>> list(@RequestHeader("Authorization") String authorization,
                                                       @RequestHeader(value="X-Request-Id",required=false) String requestId) {
        CurrentUser user=requireAdmin(authorization);
        return ApiResponse.success(service.getBindings(user.tenantId()),resolve(requestId));
    }

    /** 当前登录用户可读取自己的角色摘要，不要求租户权限管理员身份。 */
    @GetMapping("/me")
    public ApiResponse<?> currentUserRoles(@RequestHeader("Authorization") String authorization,
                                           @RequestHeader(value="X-Request-Id",required=false) String requestId) {
        CurrentUser user=verifier.verify(authorization);
        return ApiResponse.success(service.getCurrentUserRoles(user.tenantId(), user.userId()),resolve(requestId));
    }

    /** 创建当前租户用户组织角色绑定 */
    @PostMapping
    public ApiResponse<RoleBindingResponse> create(@RequestHeader("Authorization") String authorization,
                                                   @RequestHeader(value="X-Request-Id",required=false) String requestId,
                                                   @Valid @RequestBody RoleBindingRequest request) {
        CurrentUser user=requireAdmin(authorization);
        return ApiResponse.success(service.createBinding(user.tenantId(),request),resolve(requestId));
    }

    /** 删除当前租户角色绑定 */
    @DeleteMapping("/{bindingId}")
    public ApiResponse<Void> delete(@RequestHeader("Authorization") String authorization,
                                    @RequestHeader(value="X-Request-Id",required=false) String requestId,
                                    @PathVariable long bindingId) {
        CurrentUser user=requireAdmin(authorization); service.deleteBinding(user.tenantId(),bindingId);
        return ApiResponse.success(null,resolve(requestId));
    }

    /** 校验租户权限管理员固定边界 */
    private CurrentUser requireAdmin(String authorization) { CurrentUser user=verifier.verify(authorization); guard.requirePermissionAdministrator(user); return user; }
    /** 解析请求追踪 ID */
    private String resolve(String requestId) { return requestId==null||requestId.isBlank()?UUID.randomUUID().toString():requestId; }
}
