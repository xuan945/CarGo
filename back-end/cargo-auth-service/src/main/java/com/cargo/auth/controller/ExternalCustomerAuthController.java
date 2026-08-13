package com.cargo.auth.controller;

import com.cargo.auth.dto.ExternalCustomerLoginRequest;
import com.cargo.auth.dto.ExternalCustomerRegisterRequest;
import com.cargo.auth.dto.ExternalCustomerSessionResponse;
import com.cargo.auth.service.ExternalCustomerAuthenticationService;
import com.cargo.common.api.ApiResponse;
import jakarta.validation.Valid;

import java.util.UUID;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 外部购买与竞拍用户认证控制器
 *
 * 与后台管理账号入口分离，不产生租户、组织或 RBAC 关系
 */
@RestController
@RequestMapping("/api/v1/customer-auth")
public class ExternalCustomerAuthController {
    private final ExternalCustomerAuthenticationService service;

    /**
     * 创建外部用户认证控制器
     */
    public ExternalCustomerAuthController(ExternalCustomerAuthenticationService service) {
        this.service = service;
    }

    /**
     * 注册外部交易账号
     */
    @PostMapping("/register")
    public ApiResponse<ExternalCustomerSessionResponse> register(
            @Valid @RequestBody ExternalCustomerRegisterRequest request,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId) {
        return ApiResponse.success(service.register(request), resolve(requestId));
    }

    /**
     * 登录外部交易端
     */
    @PostMapping("/login")
    public ApiResponse<ExternalCustomerSessionResponse> login(
            @Valid @RequestBody ExternalCustomerLoginRequest request,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId) {
        return ApiResponse.success(service.login(request), resolve(requestId));
    }

    /**
     * 生成或复用请求追踪 ID
     */
    private String resolve(String requestId) {
        return requestId == null || requestId.isBlank() ? UUID.randomUUID().toString() : requestId;
    }
}
