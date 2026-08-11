package com.cargo.permission.dto;

import java.util.List;

/**
 * 数据库表字段扫描与快照响应 DTO
 *
 * 扫描完成但尚未确认时，结果只存在服务内存中。确认后同一 snapshotId 对应数据库快照。
 *
 * - snapshotId：扫描临时编号或已保存的快照编号。
 * - saved：是否已确认写入数据库。
 * - tables：表名及字段敏感级别。
 */
public record SchemaScanResponse(
        String snapshotId,
        Integer snapshotVersion,
        String defaultSensitivityLevel,
        boolean saved,
        List<Table> tables
) {
    /** 单张表的字段展示数据，不对应数据库表 */
    public record Table(String tableName, boolean rowRuleVisible, boolean columnRuleVisible, List<Field> fields) { }

    /** 单个字段展示数据，敏感级别仅允许 NO_MASKING、PARTIAL_MASKING、FULL_MASKING */
    public record Field(String fieldName, String sensitivityLevel) { }
}
