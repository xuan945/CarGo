package com.cargo.organization.client;

/** 权限中心对平台超级管理员身份的受信校验响应。 */
public record PlatformSuperAdminCheckResponse(boolean allowed) { }
