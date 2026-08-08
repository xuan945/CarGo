package com.cargo.permission.dto;

import java.time.LocalDateTime;

/** 已确认字段快照的历史列表项，不包含完整字段内容。 */
public record SchemaSnapshotSummaryResponse(
        String snapshotId,
        int snapshotVersion,
        String defaultSensitivityLevel,
        int tableCount,
        int fieldCount,
        LocalDateTime createdAt
) { }
