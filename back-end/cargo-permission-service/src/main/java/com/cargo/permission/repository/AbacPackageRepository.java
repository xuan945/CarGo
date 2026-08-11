package com.cargo.permission.repository;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** ABAC 权限包及其规则和绑定表访问 */
@Mapper
public interface AbacPackageRepository {
    @Select("SELECT id,code,name,description,schema_snapshot_id schemaSnapshotId,status,version FROM abac_package WHERE tenant_id=#{tenantId} AND deleted_at IS NULL ORDER BY id")
    List<PackageRow> findPackages(long tenantId);
    @Select("SELECT entity_id entityId,parent_mode parentMode,self_mode selfMode,child_mode childMode,ownership_field ownershipField FROM abac_row_rule WHERE tenant_id=#{tenantId} AND package_id=#{packageId} ORDER BY id")
    List<RowRule> findRows(@Param("tenantId") long tenantId, @Param("packageId") long packageId);
    @Select("SELECT entity_id entityId,trusted_network_only trustedNetworkOnly,time_ranges_json timeRangesJson,pc_only pcOnly,chromium_browser_only chromiumBrowserOnly FROM abac_column_policy WHERE tenant_id=#{tenantId} AND package_id=#{packageId} ORDER BY id")
    List<ColumnRule> findColumns(@Param("tenantId") long tenantId, @Param("packageId") long packageId);
    @Select("SELECT subject_type subjectType,subject_id subjectId FROM abac_package_binding WHERE tenant_id=#{tenantId} AND package_id=#{packageId} AND status='ACTIVE' ORDER BY id")
    List<Binding> findBindings(@Param("tenantId") long tenantId, @Param("packageId") long packageId);
    @Select("""
            SELECT b.package_id packageId,p.name packageName
            FROM abac_package_binding b
            JOIN abac_package p ON p.id=b.package_id
            WHERE b.tenant_id=#{tenantId}
              AND b.subject_type=#{subjectType}
              AND b.subject_id=#{subjectId}
              AND p.deleted_at IS NULL
              AND (#{currentPackageId} IS NULL OR b.package_id <> #{currentPackageId})
            LIMIT 1
            """)
    BindingOwner findOtherBindingOwner(
            @Param("tenantId") long tenantId,
            @Param("subjectType") String subjectType,
            @Param("subjectId") long subjectId,
            @Param("currentPackageId") Long currentPackageId
    );
    @Insert("INSERT INTO abac_package(tenant_id,code,name,description,schema_snapshot_id,status) VALUES(#{tenantId},#{code},#{name},#{description},#{schemaSnapshotId},#{status})")
    @Options(useGeneratedKeys=true,keyProperty="id") void insert(PackageWrite row);
    @Update("UPDATE abac_package SET name=#{name},description=#{description},schema_snapshot_id=#{schemaSnapshotId},status=#{status},version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND version=#{version} AND deleted_at IS NULL") int update(PackageWrite row);
    @Update("UPDATE abac_package SET deleted_at=CURRENT_TIMESTAMP(3),version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND deleted_at IS NULL") int delete(@Param("tenantId") long tenantId,@Param("id") long id);
    @Delete("DELETE FROM abac_row_rule WHERE tenant_id=#{tenantId} AND package_id=#{packageId}") void deleteRows(@Param("tenantId") long tenantId,@Param("packageId") long packageId);
    @Delete("DELETE FROM abac_column_policy WHERE tenant_id=#{tenantId} AND package_id=#{packageId}") void deleteColumns(@Param("tenantId") long tenantId,@Param("packageId") long packageId);
    @Delete("DELETE FROM abac_package_binding WHERE tenant_id=#{tenantId} AND package_id=#{packageId}") void deleteBindings(@Param("tenantId") long tenantId,@Param("packageId") long packageId);
    @Insert("INSERT INTO abac_row_rule(tenant_id,package_id,entity_id,parent_mode,self_mode,child_mode,ownership_field) VALUES(#{tenantId},#{packageId},#{entityId},#{parentMode},#{selfMode},#{childMode},#{ownershipField})") void insertRow(RowWrite row);
    @Insert("INSERT INTO abac_column_policy(tenant_id,package_id,entity_id,trusted_network_only,time_ranges_json,pc_only,chromium_browser_only) VALUES(#{tenantId},#{packageId},#{entityId},#{trustedNetworkOnly},#{timeRangesJson},#{pcOnly},#{chromiumBrowserOnly})") void insertColumn(ColumnWrite row);
    @Insert("INSERT INTO abac_package_binding(tenant_id,package_id,subject_type,subject_id,status) VALUES(#{tenantId},#{packageId},#{subjectType},#{subjectId},'ACTIVE')") void insertBinding(BindingWrite row);
    record PackageRow(long id,String code,String name,String description,String schemaSnapshotId,String status,long version) { }
    record RowRule(long entityId,String parentMode,String selfMode,String childMode,String ownershipField) { }
    record ColumnRule(long entityId,boolean trustedNetworkOnly,String timeRangesJson,boolean pcOnly,boolean chromiumBrowserOnly) { }
    record Binding(String subjectType,long subjectId) { }
    record BindingOwner(long packageId,String packageName) { }
    class PackageWrite { public Long id; public long tenantId; public String code; public String name; public String description; public String schemaSnapshotId; public String status; public long version; }
    record RowWrite(long tenantId,long packageId,long entityId,String parentMode,String selfMode,String childMode,String ownershipField) { }
    record ColumnWrite(long tenantId,long packageId,long entityId,boolean trustedNetworkOnly,String timeRangesJson,boolean pcOnly,boolean chromiumBrowserOnly) { }
    record BindingWrite(long tenantId,long packageId,String subjectType,long subjectId) { }
}
