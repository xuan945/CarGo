package com.cargo.permission.token;

/**
 * 经签名校验后的当前用户身份。
 *
 * - userId：JWT subject，对应认证账号 ID。
 * - tenantId：JWT tenantId，用于租户隔离。
 * - username：JWT 用户名，用于审计展示。
 */
public record CurrentUser(long userId, long tenantId, String username) { }
