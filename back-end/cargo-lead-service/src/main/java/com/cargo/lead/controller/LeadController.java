package com.cargo.lead.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.security.RbacRequirePermission;
import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.lead.dto.AssignLeadRequest;
import com.cargo.lead.dto.CreateLeadRequest;
import com.cargo.lead.dto.FollowLeadRequest;
import com.cargo.lead.dto.LeadDetailResponse;
import com.cargo.lead.dto.LeadPageResponse;
import com.cargo.lead.dto.LeadResponse;
import com.cargo.lead.service.LeadService;
import com.cargo.lead.token.AccessTokenVerifier;
import jakarta.servlet.http.HttpServletRequest;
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

/**
 * 销售线索 HTTP 接口控制器
 *
 * 匿名入口只负责创建车辆咨询线索。管理入口使用注解切面执行 RBAC，
 * ABAC 行级范围、Repository 查询条件与列级遮蔽统一由 LeadService 编排。
 */
@RestController
@RequestMapping("/api/v1/leads")
public class LeadController {
    private final LeadService service;

    /**
     * 创建销售线索控制器
     */
    public LeadController(LeadService service) {
        this.service = service;
    }

    /**
     * 接收消费者提交的匿名询价或试驾预约
     */
    @PostMapping
    public ApiResponse<LeadResponse> create(
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody CreateLeadRequest request
    ) {
        return ApiResponse.success(service.create(request), resolveRequestId(requestId));
    }

    /**
     * 分页查询当前用户 ABAC 范围内的销售线索
     */
    @GetMapping
    @RbacRequirePermission("sales_lead:read")
    public ApiResponse<LeadPageResponse> list(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @RequestParam long organizationId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            HttpServletRequest request
    ) {
        AccessTokenVerifier.CurrentUser user = currentUser();
        String resolvedRequestId = resolveRequestId(requestId);
        return ApiResponse.success(service.listManaged(
                user, organizationId, status, page, pageSize, resolvedRequestId,
                request.getRemoteAddr(), request.getHeader("User-Agent")), resolvedRequestId);
    }

    /**
     * 查询当前用户 ABAC 范围内的单条线索详情
     */
    @GetMapping("/{leadId}")
    @RbacRequirePermission("sales_lead:read")
    public ApiResponse<LeadDetailResponse> detail(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long leadId,
            HttpServletRequest request
    ) {
        AccessTokenVerifier.CurrentUser user = currentUser();
        String resolvedRequestId = resolveRequestId(requestId);
        return ApiResponse.success(service.detailManaged(
                user, leadId, resolvedRequestId, request.getRemoteAddr(), request.getHeader("User-Agent")),
                resolvedRequestId);
    }

    /**
     * 将线索分配给车辆所属门店内具备跟进权限的用户
     */
    @PatchMapping("/{leadId}/assignee")
    @RbacRequirePermission("sales_lead:assign")
    public ApiResponse<LeadDetailResponse> assign(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long leadId,
            @Valid @RequestBody AssignLeadRequest request,
            HttpServletRequest servletRequest
    ) {
        AccessTokenVerifier.CurrentUser user = currentUser();
        String resolvedRequestId = resolveRequestId(requestId);
        return ApiResponse.success(service.assignManaged(
                user, leadId, resolvedRequestId, request,
                servletRequest.getRemoteAddr(), servletRequest.getHeader("User-Agent")), resolvedRequestId);
    }

    /**
     * 按线索状态机记录跟进结果和备注
     */
    @PatchMapping("/{leadId}")
    @RbacRequirePermission("sales_lead:follow")
    public ApiResponse<LeadResponse> follow(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long leadId,
            @Valid @RequestBody FollowLeadRequest request
    ) {
        AccessTokenVerifier.CurrentUser user = currentUser();
        String resolvedRequestId = resolveRequestId(requestId);
        return ApiResponse.success(service.followManaged(user, leadId, resolvedRequestId, request), resolvedRequestId);
    }

    /**
     * 优先复用调用方请求 ID，缺失时生成新的追踪 ID
     */
    private String resolveRequestId(String value) {
        return value == null || value.isBlank() ? UUID.randomUUID().toString() : value;
    }

    /**
     * 读取 RBAC 切面已校验的线索后台用户
     */
    private AccessTokenVerifier.CurrentUser currentUser() {
        return RbacAuthorizationContext.requirePrincipal(AccessTokenVerifier.CurrentUser.class);
    }

}
