package com.cargo.auth.dto;

/** 登录响应中的可切换租户摘要，不对应独立持久化实体 */
public record TenantOption(long tenantId, String tenantName, String tenantType) { }
