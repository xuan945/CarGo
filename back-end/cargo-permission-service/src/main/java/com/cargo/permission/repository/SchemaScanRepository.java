package com.cargo.permission.repository;

import com.cargo.permission.dto.SchemaSnapshotSummaryResponse;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 已确认数据库结构快照的数据访问边界 */
@Mapper
public interface SchemaScanRepository {
    @Insert("INSERT INTO permission_schema_snapshot(snapshot_id, snapshot_version, default_sensitivity_level, table_count, field_count) VALUES(#{snapshotId}, #{snapshotVersion}, #{defaultSensitivityLevel}, #{tableCount}, #{fieldCount})")
    void createSnapshot(Snapshot snapshot);

    @Insert("INSERT INTO permission_schema_snapshot_table(snapshot_id,table_name,row_rule_visible,column_rule_visible) VALUES(#{snapshotId},#{tableName},#{rowRuleVisible},#{columnRuleVisible})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void createTable(SnapshotTable table);

    @Insert("INSERT INTO permission_schema_snapshot_field(snapshot_table_id, field_name, sensitivity_level) VALUES(#{snapshotTableId}, #{fieldName}, #{sensitivityLevel})")
    void createField(SnapshotField field);

    @Select("SELECT snapshot_id AS snapshotId, snapshot_version AS snapshotVersion, default_sensitivity_level AS defaultSensitivityLevel, table_count AS tableCount, field_count AS fieldCount, created_at AS createdAt FROM permission_schema_snapshot WHERE snapshot_id=#{snapshotId}")
    Snapshot findSnapshot(@Param("snapshotId") String snapshotId);

    @Select("SELECT t.table_name tableName,t.row_rule_visible rowRuleVisible,t.column_rule_visible columnRuleVisible,f.field_name fieldName,f.sensitivity_level sensitivityLevel FROM permission_schema_snapshot_table t JOIN permission_schema_snapshot_field f ON f.snapshot_table_id=t.id WHERE t.snapshot_id=#{snapshotId} ORDER BY t.table_name,f.field_name")
    List<SnapshotField> findFields(@Param("snapshotId") String snapshotId);

    @Select("SELECT snapshot_id AS snapshotId, snapshot_version AS snapshotVersion, default_sensitivity_level AS defaultSensitivityLevel, table_count AS tableCount, field_count AS fieldCount, created_at AS createdAt FROM permission_schema_snapshot ORDER BY snapshot_version DESC LIMIT #{limit}")
    List<SchemaSnapshotSummaryResponse> findSnapshotSummaries(@Param("limit") int limit);

    @Select("SELECT COALESCE(MAX(snapshot_version), 0) FROM permission_schema_snapshot")
    int findLatestVersion();

    @Select("SELECT default_sensitivity_level FROM permission_schema_snapshot ORDER BY snapshot_version DESC LIMIT 1")
    String findLatestDefaultSensitivityLevel();

    @Select("SELECT COUNT(*) FROM permission_schema_snapshot WHERE snapshot_id=#{snapshotId}")
    int countBySnapshotId(@Param("snapshotId") String snapshotId);

    class Snapshot {
        private String snapshotId;
        private int snapshotVersion;
        private String defaultSensitivityLevel;
        private int tableCount;
        private int fieldCount;
        public String getSnapshotId() { return snapshotId; }
        public void setSnapshotId(String value) { snapshotId = value; }
        public int getSnapshotVersion() { return snapshotVersion; }
        public void setSnapshotVersion(int value) { snapshotVersion = value; }
        public String getDefaultSensitivityLevel() { return defaultSensitivityLevel; }
        public void setDefaultSensitivityLevel(String value) { defaultSensitivityLevel = value; }
        public int getTableCount() { return tableCount; }
        public void setTableCount(int value) { tableCount = value; }
        public int getFieldCount() { return fieldCount; }
        public void setFieldCount(int value) { fieldCount = value; }
    }

    class SnapshotTable {
        private Long id;
        private String snapshotId;
        private String tableName;
        private boolean rowRuleVisible;
        private boolean columnRuleVisible;
        public Long getId() { return id; }
        public void setId(Long value) { id = value; }
        public String getSnapshotId() { return snapshotId; }
        public void setSnapshotId(String value) { snapshotId = value; }
        public String getTableName() { return tableName; }
        public void setTableName(String value) { tableName = value; }
        public boolean isRowRuleVisible() { return rowRuleVisible; }
        public void setRowRuleVisible(boolean value) { rowRuleVisible = value; }
        public boolean isColumnRuleVisible() { return columnRuleVisible; }
        public void setColumnRuleVisible(boolean value) { columnRuleVisible = value; }
    }

    class SnapshotField {
        private Long snapshotTableId;
        private String tableName;
        private boolean rowRuleVisible;
        private boolean columnRuleVisible;
        private String fieldName;
        private String sensitivityLevel;
        public Long getSnapshotTableId() { return snapshotTableId; }
        public void setSnapshotTableId(Long value) { snapshotTableId = value; }
        public String getTableName() { return tableName; }
        public void setTableName(String value) { tableName = value; }
        public boolean isRowRuleVisible() { return rowRuleVisible; }
        public void setRowRuleVisible(boolean value) { rowRuleVisible = value; }
        public boolean isColumnRuleVisible() { return columnRuleVisible; }
        public void setColumnRuleVisible(boolean value) { columnRuleVisible = value; }
        public String getFieldName() { return fieldName; }
        public void setFieldName(String value) { fieldName = value; }
        public String getSensitivityLevel() { return sensitivityLevel; }
        public void setSensitivityLevel(String value) { sensitivityLevel = value; }
    }
}
