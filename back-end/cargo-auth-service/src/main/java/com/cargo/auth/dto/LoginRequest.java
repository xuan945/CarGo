package com.cargo.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 登录接口 POST /api/v1/auth/login 的请求 DTO。
 *
 * 接收客户端提交的凭据，并在进入 Service 前完成基础非空和长度校验。
 * DTO 只用于 API 输入，不对应任何数据库表，也不会在数据库中保存。
 *
 * - account：登录账号；当前映射为用户名，不能为空且最长 64 个字符。
 * - password：用户输入的明文密码，仅用于本次 BCrypt 比对，不能为空且最长 128 个字符。
 *   禁止记录到日志、响应或数据库。
 */
public record LoginRequest(
        @NotBlank(message = "账号不能为空") @Size(max = 64, message = "账号长度不能超过64") String account,
        @NotBlank(message = "密码不能为空") @Size(max = 128, message = "密码长度不能超过128") String password
) { }
