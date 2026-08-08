package com.cargo.permission.service;

import com.cargo.permission.dto.AuditContext;
import com.cargo.permission.dto.SaveSchemaSnapshotRequest;
import com.cargo.permission.dto.SchemaScanResponse;
import com.cargo.permission.dto.SchemaSnapshotSummaryResponse;
import java.util.List;

/** 数据库表字段扫描业务接口，扫描暂存内存，确认后保存单表字段快照 */
public interface SchemaScanService {
    SchemaScanResponse scan(AuditContext auditContext);
    SchemaScanResponse confirm(String scanId, SaveSchemaSnapshotRequest request, AuditContext auditContext);
    SchemaScanResponse get(String snapshotId, AuditContext auditContext);
    List<SchemaSnapshotSummaryResponse> listSnapshots(int limit, AuditContext auditContext);
}
