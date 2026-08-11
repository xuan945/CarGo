package com.cargo.vehicle.dto;

import java.util.List;

/**
 * 权限中心返回给车辆服务的 ABAC 数据范围 DTO
 *
 * 本 DTO 不对应数据库表。
 *
 * - rowScope：生效的行级范围类型；null 表示该资源未启用 ABAC。
 * - organizationIds：允许访问的组织 ID 集合。
 * - fieldMasks：字段遮蔽指令，供响应映射层使用。
 */
public record AbacDataScope(
        String rowScope,
        List<Long> organizationIds,
        String userField,
        Long userId,
        List<FieldMask> fieldMasks
) {
    /** 字段遮蔽指令，不对应数据库表。 */
    public record FieldMask(String fieldName, String maskStrategy) { }
}
