package com.cargo.lead.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.lead.client.PermissionClient;
import com.cargo.lead.client.OrganizationMembershipClient;
import com.cargo.lead.dto.AssignLeadRequest;
import com.cargo.lead.dto.CreateLeadRequest;
import com.cargo.lead.dto.FollowLeadRequest;
import com.cargo.lead.dto.LeadPageResponse;
import com.cargo.lead.dto.LeadResponse;
import com.cargo.lead.dto.LeadDetailResponse;
import com.cargo.lead.dto.AbacDataScope;
import com.cargo.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import com.cargo.lead.service.LeadAbacResponseMapper;
import com.cargo.lead.service.LeadService;
import com.cargo.lead.token.AccessTokenVerifier;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import jakarta.servlet.http.HttpServletRequest;

/** 线索 HTTP 控制器，匿名创建与管理端授权边界分离。 */
@RestController
@RequestMapping("/api/v1/leads")
public class LeadController {
    private final LeadService service;
    private final AccessTokenVerifier verifier;
    private final PermissionClient permissions;
    private final OrganizationMembershipClient organizationClient;

    /** 创建线索控制器。 */
    public LeadController(
            LeadService service,
            AccessTokenVerifier verifier,
            PermissionClient permissions,
            OrganizationMembershipClient organizationClient
    ) {
        this.service = service;
        this.verifier = verifier;
        this.permissions = permissions;
        this.organizationClient = organizationClient;
    }

    /** 匿名创建询价或试驾预约。 */
    @PostMapping
    public ApiResponse<LeadResponse> create(
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody CreateLeadRequest request
    ) {
        return ApiResponse.success(service.create(request), resolveRequestId(requestId));
    }

    /** 分页查询组织线索。 */
    @GetMapping
    public ApiResponse<LeadPageResponse> list(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @RequestParam long organizationId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
            , HttpServletRequest request
    ) {
        AccessTokenVerifier.CurrentUser user = verifier.verify(authorization);
        AbacDataScope scope = requireScope(user, "sales_lead:read", organizationId, requestId);
        var context = organizationClient.getAbacContext(user.tenantId(), user.userId());
        boolean mayManageAnyLead = permissions.allowed(
                user, "sales_lead:assign", context.organizationId());
        LeadPageResponse result = service.list(
                user.tenantId(),
                user.userId(),
                scope.organizationIds(),
                scope.userRestrictedOrganizationIds(),
                status,
                page,
                pageSize,
                scope.userField(),
                scope.userId(),
                mayManageAnyLead
        );
        var masks = permissions.resolveFieldMasks(user.userId(), user.tenantId(), context, requestId, request.getRemoteAddr(), request.getHeader("User-Agent"));
        var mapped = new LeadPageResponse(result.items().stream().map(item -> LeadAbacResponseMapper.mask(item, masks)).toList(), result.total(), result.page(), result.pageSize());
        return ApiResponse.success(mapped, resolveRequestId(requestId));
    }

    /** 查询线索详情。 */
    @GetMapping("/{leadId}")
    public ApiResponse<LeadDetailResponse> detail(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long leadId
            , HttpServletRequest request
    ) {
        AccessTokenVerifier.CurrentUser user = verifier.verify(authorization);
        long organizationId = service.organizationId(user.tenantId(), leadId);
        AbacDataScope scope = requireScope(user, "sales_lead:read", organizationId, requestId);
        var context = organizationClient.getAbacContext(user.tenantId(), user.userId());
        boolean mayManageAnyLead = permissions.allowed(
                user, "sales_lead:assign", context.organizationId());
        LeadDetailResponse result = service.detail(
                user.tenantId(),
                user.userId(),
                leadId,
                scope.requiresUserMatch(organizationId) ? scope.userField() : null,
                scope.userId(),
                mayManageAnyLead
        );
        var masks = permissions.resolveFieldMasks(user.userId(), user.tenantId(), context, requestId, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ApiResponse.success(LeadAbacResponseMapper.mask(result, masks), resolveRequestId(requestId));
    }

    /** 分配线索负责人。 */
    @PatchMapping("/{leadId}/assignee")
    public ApiResponse<LeadDetailResponse> assign(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long leadId,
            @Valid @RequestBody AssignLeadRequest request,
            HttpServletRequest servletRequest
    ) {
        AccessTokenVerifier.CurrentUser user = verifier.verify(authorization);
        long organizationId = service.organizationId(user.tenantId(), leadId);
        requireScope(user, "sales_lead:assign", organizationId, requestId);
        String resolvedRequestId = resolveRequestId(requestId);
        LeadDetailResponse result = service.assign(
                user.tenantId(),
                user.userId(),
                leadId,
                resolvedRequestId,
                request
        );
        var context = organizationClient.getAbacContext(user.tenantId(), user.userId());
        var masks = permissions.resolveFieldMasks(user.userId(), user.tenantId(), context, resolvedRequestId, servletRequest.getRemoteAddr(), servletRequest.getHeader("User-Agent"));
        return ApiResponse.success(LeadAbacResponseMapper.mask(result, masks), resolvedRequestId);
    }

    /** 跟进线索状态和备注。 */
    @PatchMapping("/{leadId}")
    public ApiResponse<LeadResponse> follow(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long leadId,
            @Valid @RequestBody FollowLeadRequest request
    ) {
        AccessTokenVerifier.CurrentUser user = verifier.verify(authorization);
        long organizationId = service.organizationId(user.tenantId(), leadId);
        AbacDataScope scope = requireScope(user, "sales_lead:follow", organizationId, requestId);
        var context = organizationClient.getAbacContext(user.tenantId(), user.userId());
        boolean mayManageAnyLead = permissions.allowed(
                user, "sales_lead:assign", context.organizationId());
        String resolvedRequestId = resolveRequestId(requestId);
        LeadResponse result = service.follow(
                user.tenantId(),
                user.userId(),
                leadId,
                resolvedRequestId,
                request,
                scope.requiresUserMatch(organizationId) ? scope.userField() : null,
                scope.userId(),
                mayManageAnyLead
        );
        return ApiResponse.success(result, resolvedRequestId);
    }

    private String resolveRequestId(String value) {
        return value == null || value.isBlank() ? UUID.randomUUID().toString() : value;
    }

    /** 按租户角色执行 RBAC，再校验目标线索是否落在 ABAC 组织与用户范围内。 */
    private AbacDataScope requireScope(
            AccessTokenVerifier.CurrentUser user,
            String action,
            long targetOrganizationId,
            String requestId
    ) {
        var context = organizationClient.getAbacContext(user.tenantId(), user.userId());
        permissions.require(user, action, context.organizationId());
        AbacDataScope scope = permissions.resolveDataScope(user, context, requestId);
        if (!scope.organizationIds().contains(targetOrganizationId)) {
            throw new BusinessException("POLICY_DENIED", "当前用户没有访问目标组织线索的权限", HttpStatus.FORBIDDEN);
        }
        return scope;
    }

}
