package com.cargo.auth.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import java.util.List;

/**
 * 受信内部批量会话撤销请求 DTO
 *
 * 用于 POST /internal/sessions/revoke，不对应数据库表。
 *
 * - userIds：需要立即失效全部登录令牌的用户 ID。
 */
public record RevokeUserSessionsRequest(@NotEmpty List<@Positive Long> userIds) { }
