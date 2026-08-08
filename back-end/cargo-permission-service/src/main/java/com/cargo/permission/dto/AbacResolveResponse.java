package com.cargo.permission.dto;

import java.util.List;

/** ABAC 运行时解析结果 DTO，不对应数据库表 */
public record AbacResolveResponse(boolean allowed, String reason, Long packageId, String tenantField,
                                  String organizationField, String rowScope, String userField,
                                  List<Long> organizationIds, List<FieldMask> fieldMasks) {
    public record FieldMask(String fieldName, String maskStrategy) { }
}
