package com.cargo.lead.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.lead.client.PermissionClient;
import com.cargo.lead.dto.AssignLeadRequest;
import com.cargo.lead.dto.CreateLeadRequest;
import com.cargo.lead.dto.FollowLeadRequest;
import com.cargo.lead.dto.LeadDetailResponse;
import com.cargo.lead.dto.LeadPageResponse;
import com.cargo.lead.dto.LeadResponse;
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

/** 线索 HTTP 控制器，匿名创建与管理端授权边界分离。 */
@RestController
@RequestMapping("/api/v1/leads")
public class LeadController {
    private final LeadService service;
    private final AccessTokenVerifier verifier;
    private final PermissionClient permissions;

    /** 创建线索控制器。 */
    public LeadController(
            LeadService service,
            AccessTokenVerifier verifier,
            PermissionClient permissions
    ) {
        this.service = service;
        this.verifier = verifier;
        this.permissions = permissions;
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
    ) {
        AccessTokenVerifier.CurrentUser user = verifier.verify(authorization);
        permissions.require(user, "sales_lead:read", organizationId);
        boolean mayManageAnyLead = permissions.allowed(user, "sales_lead:assign", organizationId);
        LeadPageResponse result = service.list(
                user.tenantId(),
                user.userId(),
                organizationId,
                status,
                page,
                pageSize,
                mayManageAnyLead
        );
        return ApiResponse.success(result, resolveRequestId(requestId));
    }

    /** 查询线索详情。 */
    @GetMapping("/{leadId}")
    public ApiResponse<LeadDetailResponse> detail(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long leadId
    ) {
        AccessTokenVerifier.CurrentUser user = verifier.verify(authorization);
        long organizationId = service.organizationId(user.tenantId(), leadId);
        permissions.require(user, "sales_lead:read", organizationId);
        boolean mayManageAnyLead = permissions.allowed(user, "sales_lead:assign", organizationId);
        LeadDetailResponse result = service.detail(
                user.tenantId(),
                user.userId(),
                leadId,
                mayManageAnyLead
        );
        return ApiResponse.success(result, resolveRequestId(requestId));
    }

    /** 分配线索负责人。 */
    @PatchMapping("/{leadId}/assignee")
    public ApiResponse<LeadDetailResponse> assign(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long leadId,
            @Valid @RequestBody AssignLeadRequest request
    ) {
        AccessTokenVerifier.CurrentUser user = verifier.verify(authorization);
        long organizationId = service.organizationId(user.tenantId(), leadId);
        permissions.require(user, "sales_lead:assign", organizationId);
        String resolvedRequestId = resolveRequestId(requestId);
        LeadDetailResponse result = service.assign(
                user.tenantId(),
                user.userId(),
                leadId,
                resolvedRequestId,
                request
        );
        return ApiResponse.success(result, resolvedRequestId);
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
        permissions.require(user, "sales_lead:follow", organizationId);
        boolean mayManageAnyLead = permissions.allowed(user, "sales_lead:assign", organizationId);
        String resolvedRequestId = resolveRequestId(requestId);
        LeadResponse result = service.follow(
                user.tenantId(),
                user.userId(),
                leadId,
                resolvedRequestId,
                request,
                mayManageAnyLead
        );
        return ApiResponse.success(result, resolvedRequestId);
    }

    private String resolveRequestId(String value) {
        return value == null || value.isBlank() ? UUID.randomUUID().toString() : value;
    }
}
