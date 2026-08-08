package com.cargo.permission.dto;

/** 用户组织角色绑定响应 DTO，不对应数据库表 */
public record RoleBindingResponse(long id, long userId, long organizationId, long roleId, String status) { }
