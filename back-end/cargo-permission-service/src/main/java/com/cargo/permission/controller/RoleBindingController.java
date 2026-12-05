package com.cargo.permission.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.observability.AuditOperation;
import com.cargo.common.security.RbacRequirePermission;
import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.permission.dto.RoleBindingRequest;
import com.cargo.permission.dto.RoleBindingResponse;
import com.cargo.permission.service.PermissionConfigurationService;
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

    /** 创建角色绑定控制器 */
    public RoleBindingController(
            PermissionConfigurationService service,
            AccessTokenVerifier verifier
    ) {
        this.service = service;
        this.verifier = verifier;
    }

    /** 查询当前租户全部角色绑定 */
    @GetMapping
    @RbacRequirePermission("permission:admin")
    @AuditOperation(action = "ROLE_BINDING_LIST_VIEWED", resourceType = "role_binding")
    public ApiResponse<List<RoleBindingResponse>> list(@RequestHeader("Authorization") String authorization,
                                                       @RequestHeader(value="X-Request-Id",required=false) String requestId) {
        CurrentUser user=RbacAuthorizationContext.requirePrincipal(CurrentUser.class);
        return ApiResponse.success(service.getBindings(user.tenantId()),resolve(requestId));
    }

    /** 当前登录用户可读取自己的角色摘要，不要求租户权限管理员身份。 */
    @GetMapping("/me")
    public ApiResponse<?> currentUserRoles(@RequestHeader("Authorization") String authorization,
                                           @RequestHeader(value="X-Request-Id",required=false) String requestId) {
        // 此接口不标注 RbacRequirePermission，普通后台用户也需要读取自己的角色摘要。
        // 因此它自行完成一次认证，不能依赖仅由 RBAC 切面写入的请求上下文。
        CurrentUser user=verifier.verify(authorization);
        return ApiResponse.success(service.getCurrentUserRoles(user.tenantId(), user.userId()),resolve(requestId));
    }

    /** 创建当前租户用户组织角色绑定 */
    @PostMapping
    @RbacRequirePermission("permission:admin")
    @AuditOperation(action = "ROLE_BINDING_CREATED", resourceType = "role_binding")
    public ApiResponse<RoleBindingResponse> create(@RequestHeader("Authorization") String authorization,
                                                   @RequestHeader(value="X-Request-Id",required=false) String requestId,
                                                   @Valid @RequestBody RoleBindingRequest request) {
        CurrentUser user=RbacAuthorizationContext.requirePrincipal(CurrentUser.class);
        return ApiResponse.success(service.createBinding(user.tenantId(),request),resolve(requestId));
    }

    /** 删除当前租户角色绑定 */
    @DeleteMapping("/{bindingId}")
    @RbacRequirePermission("permission:admin")
    @AuditOperation(
            action = "ROLE_BINDING_DELETED",
            resourceType = "role_binding",
            resourceIdVariable = "bindingId"
    )
    public ApiResponse<Void> delete(@RequestHeader("Authorization") String authorization,
                                    @RequestHeader(value="X-Request-Id",required=false) String requestId,
                                    @PathVariable long bindingId) {
        CurrentUser user = RbacAuthorizationContext.requirePrincipal(CurrentUser.class);
        service.deleteBinding(user.tenantId(), bindingId);
        return ApiResponse.success(null, resolve(requestId));
    }

    /** 解析请求追踪 ID */
    private String resolve(String requestId) {
        return requestId == null || requestId.isBlank()
                ? UUID.randomUUID().toString()
                : requestId;
    }
}
