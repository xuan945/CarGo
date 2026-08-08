package com.cargo.auth.dto;

/**
 * 登录和刷新接口共用的成功响应 DTO。
 *
 * 返回访问令牌、用于后续轮换的 refresh token 以及最小用户摘要。该 DTO 是 API 输出，
 * 不对应数据库表；前端不得将令牌写入可被任意脚本读取的位置。
 *
 * - accessToken：短期 JWT，用于调用需要登录的业务接口。
 * - refreshToken：长期 JWT，只能调用刷新接口且仅可使用一次；刷新成功后必须替换旧值。
 * - expiresIn：accessToken 的有效秒数，不是 Unix 时间戳。
 * - user：当前登录用户的安全摘要，类型为 AuthUser。
 */
public record LoginResponse(
        String accessToken,
        String refreshToken,
        long expiresIn,
        AuthUser user
) { }
