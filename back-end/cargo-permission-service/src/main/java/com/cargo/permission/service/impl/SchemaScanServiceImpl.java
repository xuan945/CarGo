package com.cargo.permission.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.permission.config.PermissionProperties;
import com.cargo.permission.dto.AuditContext;
import com.cargo.permission.dto.SaveSchemaSnapshotRequest;
import com.cargo.permission.dto.SchemaScanResponse;
import com.cargo.permission.dto.SchemaSnapshotSummaryResponse;
import com.cargo.permission.repository.SchemaScanRepository;
import com.cargo.permission.repository.SchemaScanRepository.SnapshotField;
import com.cargo.permission.repository.PermissionConfigurationRepository;
import com.cargo.permission.service.PermissionAuditService;
import com.cargo.permission.service.SchemaScanService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 数据库表字段扫描业务实现
 *
 * 扫描固定使用权限服务当前数据源，只读取当前数据库的表名和字段名。扫描结果先保存在内存，
 * 平台超级管理员确认字段遮蔽等级后才写入 permission_schema_scan 单表。
 */
@Service
public class SchemaScanServiceImpl implements SchemaScanService {
    private static final String DEFAULT_SENSITIVITY_LEVEL = "NO_MASKING";
    private static final Set<String> SENSITIVITY_LEVELS = Set.of(
            "NO_MASKING", "PARTIAL_MASKING", "FULL_MASKING"
    );

    private final SchemaScanRepository scanRepository;
    private final PermissionConfigurationRepository configurationRepository;
    private final PermissionAuditService permissionAuditService;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;
    private final ConcurrentHashMap<String, List<SchemaScanResponse.Table>> pendingScans = new ConcurrentHashMap<>();

    /** 创建扫描服务并使用权限服务的当前数据库连接 */
    public SchemaScanServiceImpl(
            SchemaScanRepository scanRepository,
            PermissionConfigurationRepository configurationRepository,
            PermissionAuditService permissionAuditService,
            ObjectMapper objectMapper,
            PermissionProperties permissionProperties,
            DataSource primaryDataSource
    ) {
        this.scanRepository = scanRepository;
        this.configurationRepository = configurationRepository;
        this.permissionAuditService = permissionAuditService;
        this.objectMapper = objectMapper;
        this.jdbcTemplate = new JdbcTemplate(primaryDataSource);
        this.jdbcTemplate.setQueryTimeout(Math.max(permissionProperties.schemaScanTimeoutSeconds(), 1));
    }

    /** 扫描当前数据库的全部业务表和字段，只把结果暂存在内存 */
    @Override
    public SchemaScanResponse scan(AuditContext auditContext) {
        String schemaName = currentSchemaName();
        List<SchemaScanResponse.Table> tables = new ArrayList<>();
        try {
            List<String> tableNames = jdbcTemplate.queryForList("""
                    SELECT TABLE_NAME
                    FROM information_schema.TABLES
                    WHERE TABLE_SCHEMA = ? AND TABLE_TYPE = 'BASE TABLE'
                    ORDER BY TABLE_NAME
                    """, String.class, schemaName);
            for (String tableName : tableNames) {
                List<SchemaScanResponse.Field> fields = jdbcTemplate.queryForList("""
                        SELECT COLUMN_NAME
                        FROM information_schema.COLUMNS
                        WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ?
                        ORDER BY ORDINAL_POSITION
                        """, String.class, schemaName, tableName).stream()
                        .map(fieldName -> new SchemaScanResponse.Field(fieldName, latestDefaultSensitivityLevel()))
                        .toList();
                tables.add(new SchemaScanResponse.Table(tableName, false, false, fields));
            }
        } catch (Exception exception) {
            throw new BusinessException(
                    "SCHEMA_SCAN_FAILED", "数据库表结构扫描失败", HttpStatus.BAD_GATEWAY
            );
        }
        String scanId = UUID.randomUUID().toString();
        pendingScans.put(scanId, List.copyOf(tables));
        permissionAuditService.recordSuccess(auditContext, "SCHEMA_SCAN_COMPLETED", "schema_scan", scanId);
        return new SchemaScanResponse(scanId, null, latestDefaultSensitivityLevel(), false, tables);
    }

    /** 校验前端编辑结果并按快照、表、字段三层结构持久化 */
    @Override
    @Transactional
    public synchronized SchemaScanResponse confirm(
            String scanId,
            SaveSchemaSnapshotRequest request,
            AuditContext auditContext
    ) {
        List<SchemaScanResponse.Table> originalTables = pendingScans.get(scanId);
        if (originalTables == null) {
            throw scanNotFound();
        }
        String defaultSensitivityLevel = normalizeSensitivityLevel(request.defaultSensitivityLevel());
        validateConfirmedTables(originalTables, request.tables());
        int fieldCount = 0;
        for (SaveSchemaSnapshotRequest.Table table : request.tables()) {
            fieldCount += table.fields().size();
        }
        SchemaScanRepository.Snapshot snapshot = new SchemaScanRepository.Snapshot();
        snapshot.setSnapshotId(scanId);
        snapshot.setSnapshotVersion(scanRepository.findLatestVersion() + 1);
        snapshot.setDefaultSensitivityLevel(defaultSensitivityLevel);
        snapshot.setTableCount(request.tables().size());
        snapshot.setFieldCount(fieldCount);
        scanRepository.createSnapshot(snapshot);
        for (SaveSchemaSnapshotRequest.Table table : request.tables()) {
            SchemaScanRepository.SnapshotTable snapshotTable = new SchemaScanRepository.SnapshotTable();
            snapshotTable.setSnapshotId(scanId);
            snapshotTable.setTableName(table.tableName().trim());
            snapshotTable.setRowRuleVisible(table.rowRuleVisible());
            snapshotTable.setColumnRuleVisible(table.columnRuleVisible());
            scanRepository.createTable(snapshotTable);
            for (SaveSchemaSnapshotRequest.Field field : table.fields()) {
                SnapshotField snapshotField = new SnapshotField();
                snapshotField.setSnapshotTableId(snapshotTable.getId());
                snapshotField.setFieldName(field.fieldName().trim());
                snapshotField.setSensitivityLevel(normalizeSensitivityLevel(field.sensitivityLevel()));
                scanRepository.createField(snapshotField);
            }
        }
        synchronizeAbacCatalog(request.tables());
        pendingScans.remove(scanId, originalTables);
        permissionAuditService.recordSuccess(auditContext, "SCHEMA_SNAPSHOT_CONFIRMED", "schema_scan", scanId);
        return get(scanId, auditContext);
    }

    /** 将已确认快照中平台开放的全部表投影为租户可选择的 ABAC 实体与字段。 */
    private void synchronizeAbacCatalog(List<SaveSchemaSnapshotRequest.Table> tables) {
        String schemaName = currentSchemaName();
        Map<String, PermissionConfigurationRepository.ResourceRow> resourcesByTable = new LinkedHashMap<>();
        for (PermissionConfigurationRepository.ResourceRow resource : configurationRepository.findResources()) {
            resourcesByTable.put(resource.resourceType(), resource);
        }
        PermissionConfigurationRepository.ResourceRow flashSale = resourcesByTable.get("flash_sale");
        if (flashSale != null) {
            resourcesByTable.put("flash_sale_campaign", flashSale);
        }
        Set<String> existingEntityTables = new HashSet<>();
        for (PermissionConfigurationRepository.EntityRow entity : configurationRepository.findEntities()) {
            existingEntityTables.add(entity.tableName());
        }

        for (SaveSchemaSnapshotRequest.Table table : tables) {
            String tableName = table.tableName().trim();
            if (!table.rowRuleVisible() && !table.columnRuleVisible()
                    && !existingEntityTables.contains(tableName)) {
                continue;
            }
            List<String> fieldNames = table.fields().stream()
                    .map(field -> field.fieldName().trim())
                    .toList();
            if (fieldNames.isEmpty()) {
                continue;
            }

            boolean hasTenantField = fieldNames.contains("tenant_id");
            String primaryKeyField = fieldNames.contains("id") ? "id" : fieldNames.get(0);
            PermissionConfigurationRepository.ResourceRow resource = resourcesByTable.get(tableName);
            List<String> userFields = fieldNames.stream()
                    .filter(field -> field.equals("user_id") || field.endsWith("_user_id"))
                    .toList();
            PermissionConfigurationRepository.EntityWrite entity = new PermissionConfigurationRepository.EntityWrite();
            // 资源登记只服务于运行时接口鉴权，不限制平台管理员向租户开放表元数据
            entity.resourceType = resource == null ? tableName : resource.resourceType();
            entity.ownerService = resource == null ? "database" : resource.ownerService();
            entity.schemaName = schemaName;
            entity.tableName = tableName;
            entity.primaryKeyField = primaryKeyField;
            entity.tenantField = hasTenantField ? "tenant_id" : primaryKeyField;
            entity.organizationField = fieldNames.contains("organization_id") ? "organization_id" : null;
            entity.userFieldsJson = writeJson(userFields);
            entity.rowRuleVisible = table.rowRuleVisible();
            entity.columnRuleVisible = table.columnRuleVisible();
            entity.status = "ACTIVE";
            configurationRepository.insertEntity(entity);

            for (SaveSchemaSnapshotRequest.Field field : table.fields()) {
                String fieldName = field.fieldName().trim();
                String sensitivity = normalizeSensitivityLevel(field.sensitivityLevel());
                configurationRepository.insertField(new PermissionConfigurationRepository.FieldWrite(
                        entity.id,
                        fieldName,
                        "UNKNOWN",
                        null,
                        "id".equals(fieldName),
                        "id".equals(fieldName),
                        maskStrategy(sensitivity),
                        true
                ));
            }
        }
    }

    /** 将扫描敏感级别转换为运行时字段遮蔽策略。 */
    private String maskStrategy(String sensitivityLevel) {
        return switch (sensitivityLevel) {
            case "PARTIAL_MASKING" -> "PARTIAL_MASK";
            case "FULL_MASKING" -> "FULL_MASK";
            default -> "NONE";
        };
    }

    /** 序列化实体的用户字段候选列表。 */
    private String writeJson(List<String> values) {
        try {
            return objectMapper.writeValueAsString(values);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("ABAC 用户字段序列化失败", exception);
        }
    }

    /** 查询临时扫描结果或已确认保存的字段快照 */
    @Override
    public SchemaScanResponse get(String snapshotId, AuditContext auditContext) {
        List<SchemaScanResponse.Table> pending = pendingScans.get(snapshotId);
        if (pending != null) {
            return new SchemaScanResponse(snapshotId, null, latestDefaultSensitivityLevel(), false, pending);
        }
        SchemaScanRepository.Snapshot snapshot = scanRepository.findSnapshot(snapshotId);
        if (snapshot == null) {
            throw scanNotFound();
        }
        List<SnapshotField> fields = scanRepository.findFields(snapshotId);
        permissionAuditService.recordSuccess(auditContext, "SCHEMA_SNAPSHOT_VIEWED", "schema_scan", snapshotId);
        return new SchemaScanResponse(snapshotId, snapshot.getSnapshotVersion(), snapshot.getDefaultSensitivityLevel(), true, groupFields(fields));
    }

    /** 读取已确认快照的历史概要，临时扫描不会出现在此列表中。 */
    @Override
    public List<SchemaSnapshotSummaryResponse> listSnapshots(int limit, AuditContext auditContext) {
        int resolvedLimit = Math.max(1, Math.min(limit, 100));
        List<SchemaSnapshotSummaryResponse> snapshots = scanRepository.findSnapshotSummaries(resolvedLimit);
        permissionAuditService.recordSuccess(auditContext, "SCHEMA_SNAPSHOT_HISTORY_VIEWED", "schema_scan", "history");
        return snapshots;
    }

    /** 读取当前数据源实际连接的数据库名称 */
    private String currentSchemaName() {
        try (java.sql.Connection connection = jdbcTemplate.getDataSource().getConnection()) {
            String schemaName = connection.getCatalog();
            if (schemaName == null || schemaName.isBlank()) {
                throw new IllegalStateException("当前数据库名称为空");
            }
            return schemaName;
        } catch (Exception exception) {
            throw new BusinessException("SCHEMA_SCAN_FAILED", "无法连接数据库执行扫描", HttpStatus.BAD_GATEWAY);
        }
    }

    /** 读取最新已保存快照的默认级别，首次扫描使用无需遮蔽 */
    private String latestDefaultSensitivityLevel() {
        String configured = scanRepository.findLatestDefaultSensitivityLevel();
        return configured == null ? DEFAULT_SENSITIVITY_LEVEL : configured;
    }

    /** 确保确认请求没有遗漏或伪造扫描出的表字段 */
    private void validateConfirmedTables(
            List<SchemaScanResponse.Table> originalTables,
            List<SaveSchemaSnapshotRequest.Table> confirmedTables
    ) {
        Map<String, Set<String>> original = new LinkedHashMap<>();
        for (SchemaScanResponse.Table table : originalTables) {
            original.put(table.tableName(), table.fields().stream().map(SchemaScanResponse.Field::fieldName).collect(java.util.stream.Collectors.toSet()));
        }
        Map<String, Set<String>> confirmed = new LinkedHashMap<>();
        for (SaveSchemaSnapshotRequest.Table table : confirmedTables) {
            Set<String> fields = table.fields().stream().map(field -> field.fieldName().trim()).collect(java.util.stream.Collectors.toSet());
            confirmed.put(table.tableName().trim(), fields);
            for (SaveSchemaSnapshotRequest.Field field : table.fields()) {
                normalizeSensitivityLevel(field.sensitivityLevel());
            }
        }
        if (!original.equals(confirmed)) {
            throw new BusinessException("INVALID_SCHEMA_SNAPSHOT", "确认内容必须与扫描出的表和字段完全一致", HttpStatus.BAD_REQUEST);
        }
    }

    /** 按表名聚合数据库中已确认的字段快照 */
    private List<SchemaScanResponse.Table> groupFields(List<SnapshotField> fields) {
        Map<String, List<SchemaScanResponse.Field>> grouped = new LinkedHashMap<>();
        Map<String, Boolean> rowVisibility = new LinkedHashMap<>();
        Map<String, Boolean> columnVisibility = new LinkedHashMap<>();
        for (SnapshotField field : fields) {
            grouped.computeIfAbsent(field.getTableName(), ignored -> new ArrayList<>())
                    .add(new SchemaScanResponse.Field(field.getFieldName(), field.getSensitivityLevel()));
            rowVisibility.put(field.getTableName(), field.isRowRuleVisible());
            columnVisibility.put(field.getTableName(), field.isColumnRuleVisible());
        }
        return grouped.entrySet().stream()
                .map(entry -> new SchemaScanResponse.Table(
                        entry.getKey(),
                        rowVisibility.getOrDefault(entry.getKey(), false),
                        columnVisibility.getOrDefault(entry.getKey(), false),
                        entry.getValue()
                ))
                .toList();
    }

    /** 规范化字段敏感级别 */
    private String normalizeSensitivityLevel(String sensitivityLevel) {
        String value = sensitivityLevel == null ? "" : sensitivityLevel.trim().toUpperCase();
        if (!SENSITIVITY_LEVELS.contains(value)) {
            throw new BusinessException(
                    "INVALID_SENSITIVITY_LEVEL",
                    "敏感级别只能是 NO_MASKING、PARTIAL_MASKING 或 FULL_MASKING",
                    HttpStatus.BAD_REQUEST
            );
        }
        return value;
    }

    /** 构造扫描编号不存在或已失效错误 */
    private BusinessException scanNotFound() {
        return new BusinessException("SCHEMA_SCAN_NOT_FOUND", "扫描结果不存在或已失效，请重新扫描", HttpStatus.NOT_FOUND);
    }
}
