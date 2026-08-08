package com.cargo.permission.event;

/**
 * 角色策略版本变更事件 DTO
 *
 * - tenantId：策略所属租户。
 * - roleId：策略所属角色。
 * - roleVersion：保存策略后的角色版本。
 */
public record PolicyChangedEvent(long tenantId, long roleId, long roleVersion) { }
