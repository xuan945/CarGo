package com.cargo.vehicle.token;

/** 经签名校验后的最小身份上下文，tenantId 只能来自 JWT */
public record CurrentUser(long userId, long tenantId) { }
