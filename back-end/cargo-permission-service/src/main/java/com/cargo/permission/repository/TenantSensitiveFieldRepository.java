package com.cargo.permission.repository;

import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 租户敏感字段独立快照持久化边界 */
@Mapper
public interface TenantSensitiveFieldRepository {
    @Select("SELECT id,tenant_id tenantId,snapshot_version snapshotVersion,source_snapshot_id sourceSnapshotId FROM tenant_sensitive_snapshot WHERE tenant_id=#{tenantId} ORDER BY snapshot_version DESC LIMIT 1")
    Optional<SnapshotRow> findLatest(long tenantId);

    @Insert("INSERT INTO tenant_sensitive_snapshot(tenant_id,snapshot_version,source_snapshot_id,created_by) VALUES(#{tenantId},#{snapshotVersion},#{sourceSnapshotId},#{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insertSnapshot(SnapshotWrite row);

    @Insert("INSERT INTO tenant_sensitive_field(snapshot_id,entity_id,field_id,mask_strategy) VALUES(#{snapshotId},#{entityId},#{fieldId},#{maskStrategy})")
    void insertField(FieldWrite row);

    @Delete("DELETE FROM tenant_sensitive_field WHERE snapshot_id=#{snapshotId}")
    void deleteFields(@Param("snapshotId") long snapshotId);

    @Delete("DELETE FROM tenant_sensitive_snapshot WHERE tenant_id=#{tenantId}")
    void deleteSnapshotByTenant(@Param("tenantId") long tenantId);

    @Select("SELECT entity_id entityId,field_id fieldId,mask_strategy maskStrategy FROM tenant_sensitive_field WHERE snapshot_id=#{snapshotId} ORDER BY entity_id,field_id")
    List<FieldRow> findFields(long snapshotId);

    @Select("SELECT snapshot_id snapshotId,snapshot_version snapshotVersion FROM permission_schema_snapshot ORDER BY snapshot_version DESC LIMIT 1")
    Optional<PlatformSnapshot> findLatestPlatformSnapshot();

    @Select("SELECT COUNT(*) FROM permission_abac_field WHERE id=#{fieldId} AND entity_id=#{entityId} AND tenant_visible=1")
    int countVisibleField(@Param("entityId") long entityId, @Param("fieldId") long fieldId);

    record SnapshotRow(long id, long tenantId, int snapshotVersion, String sourceSnapshotId) { }
    record PlatformSnapshot(String snapshotId, int snapshotVersion) { }
    /** 租户敏感字段快照写入参数，id 由 MyBatis 在新增时回填 */
    class SnapshotWrite {
        public Long id;
        public long tenantId;
        public int snapshotVersion;
        public String sourceSnapshotId;
        public long createdBy;
    }
    record FieldWrite(long snapshotId, long entityId, long fieldId, String maskStrategy) { }
    record FieldRow(long entityId, long fieldId, String maskStrategy) { }
}
