package com.cargo.auth.controller;

import com.cargo.auth.dto.LoginRequest;
import com.cargo.auth.dto.LoginResponse;
import com.cargo.auth.dto.RefreshTokenRequest;
import com.cargo.auth.dto.SwitchTenantRequest;
import com.cargo.auth.service.AuthService;
import com.cargo.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证 HTTP 接口控制器
 * 接收登录和刷新令牌请求，完成 HTTP 参数校验，并将服务层结果包装为平台统一的
 * ApiResponse。它不包含密码校验、数据库查询或令牌签发等业务规则
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;

    /**
     * 创建认证服务依赖。
     * Spring 启动时注入认证业务服务。
     */
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    /**
     * 接收账号密码登录请求。
     * 校验成功后返回一对 access 和 refresh token。
     */
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.login(request);
        return ApiResponse.success(response, RequestIdHolder.get());
    }
    @PostMapping("/refresh")
    /**
     * 接收刷新令牌请求。
     * 校验旧 refresh token 后返回一对新令牌。
     */
    public ApiResponse<LoginResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        LoginResponse response = authService.refresh(request);
        return ApiResponse.success(response, RequestIdHolder.get());
    }

    /** 校验目标租户成员关系并切换当前租户上下文 */
    @PostMapping("/switch-tenant")
    public ApiResponse<LoginResponse> switchTenant(@Valid @RequestBody SwitchTenantRequest request) {
        return ApiResponse.success(authService.switchTenant(request), RequestIdHolder.get());
    }
}
