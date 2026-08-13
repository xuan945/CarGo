package com.cargo.organization.dto;

/**
 * 受信服务查询组织成员有效性的响应 DTO
 *
 * 本 DTO 不对应数据库表。
 *
 * - active：用户是否属于目标组织范围内的有效成员。
 */
public record InternalMemberScopeResponse(boolean active) { }
