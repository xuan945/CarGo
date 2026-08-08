package com.cargo.organization.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 修改组织接口 PATCH /api/v1/organizations/{id} 的请求 DTO。
 *
 * 仅允许修改名称、组织类型和状态。本 DTO 不对应数据库表。
 *
 * - name：新组织名称；为 null 时保持不变，最长 128 个字符。
 * - orgType：新组织类型；为 null 时保持不变。
 * - status：新组织状态；为 null 时保持不变。
 *   枚举值：ACTIVE、DISABLED。
 * - storeBusinessType：门店业务类型；仅 STORE 可以设置 NEW_CAR 或 PRE_OWNED。
 * - version：当前组织版本，必须与数据库一致。
 */
public record UpdateOrganizationRequest(
        @Size(max = 128, message = "组织名称不能超过128个字符") String name,
        String orgType,
        String status,
        String storeBusinessType,
        @NotNull(message = "version不能为空") Long version
) { }
