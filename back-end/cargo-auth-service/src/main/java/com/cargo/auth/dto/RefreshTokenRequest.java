package com.cargo.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 刷新令牌接口 POST /api/v1/auth/refresh 的请求 DTO。
 *
 * 接收客户端保存的 refresh token。该 DTO 不对应数据库表；服务端仅从令牌中解析
 * jti，再查询 user_refresh_session 确认其尚未撤销且未过期。
 *
 * - refreshToken：上一次登录或刷新返回的 JWT refresh token，不能为空。它是敏感凭据，
 *   不得输出到日志。
 */
public record RefreshTokenRequest(
        @NotBlank(message = "refreshToken不能为空") String refreshToken
) { }
