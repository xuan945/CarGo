package com.cargo.permission.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 业务服务请求解析 ABAC 权限包的内部 DTO
 *
 * 本 DTO 不对应数据库表，所有组织 ID 集合必须来自受信组织服务。
 *
 * - userId：当前用户 ID。
 * - tenantId：当前租户 ID。
 * - organizationId：用户直接加入的组织 ID。
 * - ancestorOrganizationIds：当前组织的祖先组织 ID，用于继承权限包绑定。
 * - descendantOrganizationIds：当前组织的有效后代组织 ID。
 * - tenantOrganizationIds：当前租户内的全部有效组织 ID。
 * - resourceType：业务建模器登记的资源编码。
 * - trustedNetwork：是否来自可信 ZeroTier 网络，由权限服务重新判定。
 * - tenantTime：兼容旧内部调用的时间字段；列级时间条件由权限服务按平台业务时区自行判定。
 * - deviceType：设备类型，由权限服务重新判定。
 * - browser：浏览器类型，由权限服务重新判定。
 */
public record AbacResolveRequest(
        @NotNull Long userId,
        @NotNull Long tenantId,
        @NotNull Long organizationId,
        List<Long> ancestorOrganizationIds,
        List<Long> descendantOrganizationIds,
        List<Long> tenantOrganizationIds,
        @NotBlank String resourceType,
        boolean trustedNetwork,
        String tenantTime,
        String deviceType,
        String browser
) { }
