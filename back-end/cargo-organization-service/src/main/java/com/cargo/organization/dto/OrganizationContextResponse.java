package com.cargo.organization.dto;

/** 当前用户可切换的有效组织上下文。 */
public record OrganizationContextResponse(long id, String name, String orgType) { }
