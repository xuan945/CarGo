package com.cargo.permission.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** 线索分配器批量查询候选成员跟进权限的请求。 */
public record LeadAssigneePermissionRequest(
        @NotNull Long organizationId,
        @NotEmpty List<@NotNull Long> userIds
) { }
