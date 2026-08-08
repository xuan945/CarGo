package com.cargo.organization.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 批量挂载组织成员请求。
 *
 * userIds 会在服务端去重并按 ID 排序，以固定数据库写锁获取顺序。
 */
public record BatchAddMembershipRequest(
        @NotEmpty @Size(max = 100) List<@Positive Long> userIds
) { }
