package com.cargo.permission.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 组织成员关系投影事件 DTO。
 *
 * 由组织服务 Outbox 事件投递给权限中心，不对应权限中心业务实体表。
 *
 * - eventId：全局唯一事件 ID，用于消费幂等。
 * - tenantId：成员所属租户。
 * - changeType：成员关系变化。枚举值：ADDED、ROLES_REPLACED、REMOVED、STATUS_CHANGED。
 * - userId：成员账号 ID。
 * - organizationId：成员关系所属组织 ID。
 * - active：组织成员关系是否仍生效；false 时需撤销该组织中的角色绑定。
 * - roleIds：仅兼容租户开通等系统初始化事件；普通成员新增为空，不得覆盖权限配置器直写的角色绑定。
 */
public record MembershipProjectionEvent(
        @NotBlank String eventId,
        @NotNull Long tenantId,
        @NotBlank String changeType,
        @NotNull Long userId,
        @NotNull Long organizationId,
        boolean active,
        List<Long> roleIds
) { }
