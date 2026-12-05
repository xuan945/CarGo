package com.cargo.organization.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.security.RbacRequirePermission;
import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.organization.dto.AddMembershipRequest;
import com.cargo.organization.dto.BatchAddMembershipRequest;
import com.cargo.organization.dto.CreateOrganizationRequest;
import com.cargo.organization.dto.OrganizationMembershipResponse;
import com.cargo.organization.dto.OrganizationMembershipPageResponse;
import com.cargo.organization.dto.MoveOrganizationRequest;
import com.cargo.organization.dto.OrganizationTreeNode;
import com.cargo.organization.dto.OrganizationContextResponse;
import com.cargo.organization.dto.UpdateMembershipStatusRequest;
import com.cargo.organization.dto.UpdateOrganizationRequest;
import com.cargo.organization.dto.CreateTenantRequest;
import com.cargo.organization.dto.TenantProvisionResponse;
import com.cargo.organization.dto.TenantSummaryResponse;
import com.cargo.organization.dto.CreateTenantUserRequest;
import com.cargo.organization.dto.CreatedTenantUserResponse;
import com.cargo.organization.dto.TenantUserSummaryResponse;
import com.cargo.organization.dto.LeadAssigneeCandidateResponse;
import com.cargo.organization.entity.Organization;
import com.cargo.organization.service.OrganizationService;
import com.cargo.organization.token.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 组织管理 HTTP 接口控制器。
 *
 * 接收组织树、组织创建、成员添加和角色更新请求；从 access token 获得用户租户上下文。
 * 不直接执行 SQL，也不包含组织树和角色分配规则。
 */
@RestController
@RequestMapping("/api/v1")
public class OrganizationController {
    private final OrganizationService organizationService;

    /**
     * 创建组织接口控制器。
     * Spring 注入组织业务服务和 access token 校验组件。
     */
    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    /**
     * 创建租户及其首个租户超级管理员。
     * 该平台级入口只接受已认证的平台超级管理员 JWT，密码不回显。
     */
    @PostMapping("/platform/tenants")
    @RbacRequirePermission("platform:tenant:create")
    public ApiResponse<TenantProvisionResponse> createTenant(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody CreateTenantRequest request
    ) {
        CurrentUser currentUser = currentUser();
        TenantProvisionResponse tenant = organizationService.createTenant(currentUser, request);
        return ApiResponse.success(tenant, resolveRequestId(requestId));
    }

    /** 查询平台租户与用户页面可选择的租户 */
    @GetMapping("/platform/tenants")
    @RbacRequirePermission("platform:tenant:create")
    public ApiResponse<List<TenantSummaryResponse>> getTenants(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        CurrentUser currentUser = currentUser();
        return ApiResponse.success(
                organizationService.getTenants(currentUser),
                resolveRequestId(requestId)
        );
    }

    /** 平台超级管理员创建普通用户并加入指定租户根组织 */
    @PostMapping("/platform/users")
    @RbacRequirePermission("platform:tenant:create")
    public ApiResponse<CreatedTenantUserResponse> createTenantUser(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody CreateTenantUserRequest request
    ) {
        CurrentUser currentUser = currentUser();
        return ApiResponse.success(
                organizationService.createTenantUser(currentUser, request),
                resolveRequestId(requestId)
        );
    }

    /** 为租户开通页搜索首个管理员，支持 ID、登录账号及姓名。 */
    @GetMapping("/platform/users")
    @RbacRequirePermission("platform:tenant:create")
    public ApiResponse<List<TenantUserSummaryResponse>> searchPlatformUsers(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @RequestParam String keyword
    ) {
        CurrentUser currentUser = currentUser();
        return ApiResponse.success(
                organizationService.searchPlatformUsers(currentUser, keyword),
                resolveRequestId(requestId)
        );
    }

    /**
     * 返回当前用户所属租户的组织树。
     * 租户范围从 Authorization 请求头中的 access token 获取。
     */
    @GetMapping("/organizations/tree")
    @RbacRequirePermission("organization:read")
    public ApiResponse<List<OrganizationTreeNode>> getTree(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        CurrentUser currentUser = currentUser();
        List<OrganizationTreeNode> tree = organizationService.getTree(currentUser);
        return ApiResponse.success(tree, resolveRequestId(requestId));
    }

    /** 返回当前用户的可切换组织上下文，不能用全量组织树替代。 */
    @GetMapping("/organizations/my-contexts")
    @RbacRequirePermission("organization:read")
    public ApiResponse<List<OrganizationContextResponse>> getMyContexts(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        CurrentUser currentUser = currentUser();
        return ApiResponse.success(organizationService.getMyContexts(currentUser), resolveRequestId(requestId));
    }

    /** 权限配置器的租户成员检索；空关键词返回当前租户全部账号。 */
    @GetMapping("/organizations/users")
    @RbacRequirePermission("organization:read")
    public ApiResponse<List<TenantUserSummaryResponse>> getTenantUsers(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @RequestParam(required = false) String keyword
    ) {
        CurrentUser currentUser = currentUser();
        return ApiResponse.success(organizationService.getTenantUsers(currentUser, keyword), resolveRequestId(requestId));
    }

    /** 线索管理的负责人候选人，仅返回当前组织及子组织的启用成员。 */
    @GetMapping("/organizations/{organizationId}/lead-assignee-candidates")
    @RbacRequirePermission("sales_lead:assign")
    public ApiResponse<List<LeadAssigneeCandidateResponse>> getLeadAssigneeCandidates(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long organizationId
    ) {
        CurrentUser currentUser = currentUser();
        return ApiResponse.success(
                organizationService.getLeadAssigneeCandidates(currentUser,organizationId),
                resolveRequestId(requestId)
        );
    }

    /** 角色绑定成员选择器：按产品规则检索全量启用用户。 */
    @GetMapping("/organizations/users/search")
    @RbacRequirePermission("organization:read")
    public ApiResponse<List<TenantUserSummaryResponse>> searchAllUsers(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @RequestParam String keyword
    ) {
        CurrentUser currentUser = currentUser();
        return ApiResponse.success(organizationService.searchAllUsers(currentUser, keyword), resolveRequestId(requestId));
    }

    /** 将全量用户选择器中的账号加入当前租户；允许先处于未分配组织状态。 */
    @PostMapping("/organizations/users/{userId}/tenant-membership")
    @RbacRequirePermission("organization:update")
    public ApiResponse<Void> addUserToCurrentTenant(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long userId
    ) {
        CurrentUser currentUser = currentUser();
        organizationService.addUserToCurrentTenant(currentUser, userId);
        return ApiResponse.success(null, resolveRequestId(requestId));
    }

    /**
     * 创建当前租户的组织节点。
     * 父组织和组织类型由业务服务进行校验。
     */
    @PostMapping("/organizations")
    @RbacRequirePermission("organization:create")
    public ApiResponse<Organization> createOrganization(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody CreateOrganizationRequest request
    ) {
        CurrentUser currentUser = currentUser();
        Organization organization = organizationService.createOrganization(currentUser, request);
        return ApiResponse.success(organization, resolveRequestId(requestId));
    }

    /**
     * 修改组织的名称、类型或状态。
     * 使用版本号避免并发覆盖他人的修改。
     */
    @PatchMapping("/organizations/{organizationId}")
    @RbacRequirePermission("organization:update")
    public ApiResponse<Organization> updateOrganization(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long organizationId,
            @Valid @RequestBody UpdateOrganizationRequest request
    ) {
        CurrentUser currentUser = currentUser();
        Organization organization = organizationService.updateOrganization(
                currentUser,
                organizationId,
                request
        );
        return ApiResponse.success(organization, resolveRequestId(requestId));
    }

    /**
     * 将组织移动到新的父组织下。
     * 业务服务会检测循环引用并重算整棵子树路径。
     */
    @PatchMapping("/organizations/{organizationId}/parent")
    @RbacRequirePermission("organization:move")
    public ApiResponse<Organization> moveOrganization(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long organizationId,
            @Valid @RequestBody MoveOrganizationRequest request
    ) {
        CurrentUser currentUser = currentUser();
        Organization organization = organizationService.moveOrganization(currentUser, organizationId, request);
        return ApiResponse.success(organization, resolveRequestId(requestId));
    }

    /**
     * 分页查询一个组织中的成员。
     * 可按成员状态筛选，状态为空时返回全部未删除成员。
     */
    @GetMapping("/organizations/{organizationId}/memberships")
    @RbacRequirePermission("organization:read")
    public ApiResponse<OrganizationMembershipPageResponse> getMemberships(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long organizationId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String status
    ) {
        CurrentUser currentUser = currentUser();
        OrganizationMembershipPageResponse memberships = organizationService.getMemberships(
                currentUser,
                organizationId,
                page,
                pageSize,
                status
        );
        return ApiResponse.success(memberships, resolveRequestId(requestId));
    }

    /**
     * 将用户加入指定组织并分配角色。
     * 组织租户归属与角色有效性由业务服务校验。
     */
    @PostMapping("/organizations/{organizationId}/memberships")
    @RbacRequirePermission("organization:update")
    public ApiResponse<OrganizationMembershipResponse> addMembership(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long organizationId,
            @Valid @RequestBody AddMembershipRequest request
    ) {
        CurrentUser currentUser = currentUser();
        OrganizationMembershipResponse membership = organizationService.addMembership(currentUser, organizationId, request);
        return ApiResponse.success(membership, resolveRequestId(requestId));
    }

    /**
     * 在单个事务内将多个用户批量挂载到同一组织。
     * 服务端固定写入顺序，避免前端并发请求引发成员唯一索引死锁。
     */
    @PostMapping("/organizations/{organizationId}/memberships/batch")
    @RbacRequirePermission("organization:update")
    public ApiResponse<List<OrganizationMembershipResponse>> addMemberships(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long organizationId,
            @Valid @RequestBody BatchAddMembershipRequest request
    ) {
        CurrentUser currentUser = currentUser();
        return ApiResponse.success(
                organizationService.addMemberships(currentUser, organizationId, request),
                resolveRequestId(requestId)
        );
    }

    /**
     * 停用或恢复组织成员。
     * 成员状态由业务服务使用版本号更新。
     */
    @PatchMapping("/memberships/{membershipId}/status")
    @RbacRequirePermission("organization:update")
    public ApiResponse<OrganizationMembershipResponse> updateMembershipStatus(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long membershipId,
            @Valid @RequestBody UpdateMembershipStatusRequest request
    ) {
        CurrentUser currentUser = currentUser();
        OrganizationMembershipResponse membership = organizationService.updateMembershipStatus(currentUser, membershipId, request);
        return ApiResponse.success(membership, resolveRequestId(requestId));
    }

    /**
     * 移除组织成员和其角色绑定。
     * 不删除认证服务中的用户账号。
     */
    @DeleteMapping("/memberships/{membershipId}")
    @RbacRequirePermission("organization:update")
    public ApiResponse<Void> removeMembership(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long membershipId
    ) {
        CurrentUser currentUser = currentUser();
        organizationService.removeMembership(currentUser, membershipId);
        return ApiResponse.success(null, resolveRequestId(requestId));
    }

    /**
     * 逻辑删除一个无下级、无有效成员的组织。
     * 版本号用于拒绝过期的删除请求。
     */
    @DeleteMapping("/organizations/{organizationId}")
    @RbacRequirePermission("organization:delete")
    public ApiResponse<Void> deleteOrganization(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long organizationId,
            @RequestParam long version
    ) {
        CurrentUser currentUser = currentUser();
        organizationService.deleteOrganization(currentUser, organizationId, version);
        return ApiResponse.success(null, resolveRequestId(requestId));
    }

    /**
     * 获取当前请求追踪 ID。
     * 优先使用网关传入值，直连调用时生成 UUID。
     */
    private String resolveRequestId(String requestId) {
        if (requestId == null || requestId.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return requestId;
    }

    /**
     * 返回权限切面已完成 token 校验后写入请求上下文的用户身份。
     * Controller 不再次解析 JWT，确保一次请求只经过一次认证与 RBAC 决策。
     */
    private CurrentUser currentUser() {
        return RbacAuthorizationContext.requirePrincipal(CurrentUser.class);
    }
}
