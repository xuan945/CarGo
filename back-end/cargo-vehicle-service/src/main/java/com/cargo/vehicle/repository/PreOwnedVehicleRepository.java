package com.cargo.vehicle.repository;

import com.cargo.vehicle.entity.PreOwnedVehicle;
import java.util.Optional; import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** pre_owned_vehicle 表访问，所有读取与更新必须带 tenantId */
@Mapper
public interface PreOwnedVehicleRepository {
 @Insert("INSERT INTO pre_owned_vehicle (tenant_id,organization_id,brand,series,model,vin,vin_hash,listed_price,status) VALUES (#{tenantId},#{organizationId},#{brand},#{series},#{model},#{vin},#{vinHash},#{listedPrice},'DRAFT')") @Options(useGeneratedKeys=true,keyProperty="id") int create(PreOwnedVehicle vehicle);
 @Select("SELECT id,tenant_id AS tenantId,organization_id AS organizationId,brand,series,model,vin,vin_hash AS vinHash,listed_price AS listedPrice,inspection_report_json AS inspectionReportJson,status,version FROM pre_owned_vehicle WHERE id=#{id} AND tenant_id=#{tenantId}") Optional<PreOwnedVehicle> findById(@Param("id") long id,@Param("tenantId") long tenantId);
 @Select("SELECT acquisition_cost FROM pre_owned_vehicle WHERE id=#{id} AND tenant_id=#{tenantId}") java.math.BigDecimal findAcquisitionCost(@Param("id") long id,@Param("tenantId") long tenantId);
 @Select("SELECT id,brand,series,model,listed_price AS listedPrice,condition_summary AS conditionSummary FROM pre_owned_vehicle WHERE status='PUBLISHED' AND (#{brand} IS NULL OR brand=#{brand}) ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}") List<PreOwnedVehicle> findPublished(@Param("brand")String brand,@Param("limit")int limit,@Param("offset")int offset);
 @Select("SELECT id,tenant_id AS tenantId,organization_id AS organizationId,brand,series,model,listed_price AS listedPrice,condition_summary AS conditionSummary,status,version FROM pre_owned_vehicle WHERE id=#{id} AND status='PUBLISHED'") Optional<PreOwnedVehicle> findPublishedById(@Param("id") long id);
 @Select("SELECT COUNT(1) FROM pre_owned_vehicle WHERE status='PUBLISHED' AND (#{brand} IS NULL OR brand=#{brand})") long countPublished(@Param("brand")String brand);
 @Select("""
         <script>
         SELECT id,tenant_id AS tenantId,organization_id AS organizationId,brand,series,model,vin,
                vin_hash AS vinHash,listed_price AS listedPrice,condition_summary AS conditionSummary,status,version
         FROM pre_owned_vehicle
         WHERE tenant_id=#{tenantId}
           AND organization_id IN
           <foreach collection="organizationIds" item="organizationId" open="(" separator="," close=")">
             #{organizationId}
           </foreach>
           AND (#{status} IS NULL OR status=#{status})
         ORDER BY id DESC
         LIMIT #{limit} OFFSET #{offset}
         </script>
         """)
 List<PreOwnedVehicle> findByOrganizations(@Param("tenantId")long tenantId,@Param("organizationIds")List<Long> organizationIds,@Param("status")String status,@Param("limit")int limit,@Param("offset")int offset);
 @Select("""
         <script>
         SELECT COUNT(1) FROM pre_owned_vehicle
         WHERE tenant_id=#{tenantId}
           AND organization_id IN
           <foreach collection="organizationIds" item="organizationId" open="(" separator="," close=")">
             #{organizationId}
           </foreach>
           AND (#{status} IS NULL OR status=#{status})
         </script>
         """)
 long countByOrganizations(@Param("tenantId")long tenantId,@Param("organizationIds")List<Long> organizationIds,@Param("status")String status);
 @Update("UPDATE pre_owned_vehicle SET inspection_report_json=CAST(#{report} AS JSON),version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND status='DRAFT' AND version=#{version}") int replaceReport(@Param("id") long id,@Param("tenantId") long tenantId,@Param("report") String report,@Param("version") long version);
 @Update("UPDATE pre_owned_vehicle SET status='PUBLISHED',version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND status='DRAFT' AND version=#{version}") int publish(@Param("id") long id,@Param("tenantId") long tenantId,@Param("version") long version);
 @Update("UPDATE pre_owned_vehicle SET status='DRAFT',version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND status='PUBLISHED' AND version=#{version}") int unpublish(@Param("id") long id,@Param("tenantId") long tenantId,@Param("version") long version);
 @Update("UPDATE pre_owned_vehicle SET status='AUCTIONING',version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND status='PUBLISHED'") int markAuctioning(@Param("id") long id,@Param("tenantId") long tenantId);
 @Update("UPDATE pre_owned_vehicle SET status='PUBLISHED',version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND status='AUCTIONING'") int restorePublishedAfterAuction(@Param("id") long id,@Param("tenantId") long tenantId);
 @Update("UPDATE pre_owned_vehicle SET brand=COALESCE(#{vehicle.brand},brand),series=COALESCE(#{vehicle.series},series),model=COALESCE(#{vehicle.model},model),listed_price=COALESCE(#{vehicle.listedPrice},listed_price),version=version+1 WHERE id=#{vehicle.id} AND tenant_id=#{vehicle.tenantId} AND status='DRAFT' AND version=#{vehicle.version}") int updateDraft(@Param("vehicle") PreOwnedVehicle vehicle);
 @Delete("DELETE FROM pre_owned_vehicle WHERE id=#{id} AND tenant_id=#{tenantId} AND status='DRAFT' AND version=#{version}") int deleteDraft(@Param("id")long id,@Param("tenantId")long tenantId,@Param("version")long version);
}
