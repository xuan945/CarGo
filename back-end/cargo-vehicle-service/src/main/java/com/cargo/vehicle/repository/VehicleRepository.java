package com.cargo.vehicle.repository;
import com.cargo.vehicle.entity.Vehicle; import java.util.List; import java.util.Optional; import org.apache.ibatis.annotations.*;
/** vehicle 表访问，管理端查询带租户边界，内部匿名留资只读取已发布车源 */
@Mapper public interface VehicleRepository {
 @Insert("INSERT INTO vehicle (tenant_id,organization_id,brand,series,model,listed_price,status) VALUES (#{tenantId},#{organizationId},#{brand},#{series},#{model},#{listedPrice},'DRAFT')") @Options(useGeneratedKeys=true,keyProperty="id") int create(Vehicle vehicle);
 @Select("SELECT id,tenant_id AS tenantId,organization_id AS organizationId,brand,series,model,listed_price AS listedPrice,status,version FROM vehicle WHERE id=#{id} AND tenant_id=#{tenantId}") Optional<Vehicle> find(@Param("id")long id,@Param("tenantId")long tenantId);
 @Select("SELECT id,tenant_id AS tenantId,organization_id AS organizationId,brand,series,model,listed_price AS listedPrice,status,version FROM vehicle WHERE id=#{id} AND status='PUBLISHED'") Optional<Vehicle> findPublishedById(@Param("id")long id);
 @Select("SELECT id,brand,series,model,listed_price AS listedPrice FROM vehicle WHERE status='PUBLISHED' AND (#{brand} IS NULL OR brand=#{brand}) ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}") List<Vehicle> findPublished(@Param("brand")String brand,@Param("limit")int limit,@Param("offset")int offset);
 @Select("SELECT COUNT(1) FROM vehicle WHERE status='PUBLISHED' AND (#{brand} IS NULL OR brand=#{brand})") long countPublished(@Param("brand")String brand);
 @Select("""
         <script>
         SELECT id,tenant_id AS tenantId,organization_id AS organizationId,brand,series,model,
                listed_price AS listedPrice,status,version
         FROM vehicle
         WHERE tenant_id=#{tenantId}
           AND organization_id IN
           <foreach collection="organizationIds" item="organizationId" open="(" separator="," close=")">
             #{organizationId}
           </foreach>
           AND (#{brand} IS NULL OR brand=#{brand})
           AND (#{status} IS NULL OR status=#{status})
         ORDER BY id DESC
         LIMIT #{limit} OFFSET #{offset}
         </script>
         """)
 List<Vehicle> findByOrganizations(@Param("tenantId")long tenantId,@Param("organizationIds")List<Long> organizationIds,@Param("brand")String brand,@Param("status")String status,@Param("limit")int limit,@Param("offset")int offset);
 @Select("""
         <script>
         SELECT COUNT(1) FROM vehicle
         WHERE tenant_id=#{tenantId}
           AND organization_id IN
           <foreach collection="organizationIds" item="organizationId" open="(" separator="," close=")">
             #{organizationId}
           </foreach>
           AND (#{brand} IS NULL OR brand=#{brand})
           AND (#{status} IS NULL OR status=#{status})
         </script>
         """)
 long countByOrganizations(@Param("tenantId")long tenantId,@Param("organizationIds")List<Long> organizationIds,@Param("brand")String brand,@Param("status")String status);
 @Update("UPDATE vehicle SET status='PUBLISHED',version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND status='DRAFT' AND version=#{version}") int publish(@Param("id")long id,@Param("tenantId")long tenantId,@Param("version")long version);
 @Update("UPDATE vehicle SET status='DRAFT',version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND status='PUBLISHED' AND version=#{version}") int unpublish(@Param("id")long id,@Param("tenantId")long tenantId,@Param("version")long version);
 @Update("UPDATE vehicle SET brand=COALESCE(#{vehicle.brand},brand),series=COALESCE(#{vehicle.series},series),model=COALESCE(#{vehicle.model},model),listed_price=COALESCE(#{vehicle.listedPrice},listed_price),version=version+1 WHERE id=#{vehicle.id} AND tenant_id=#{vehicle.tenantId} AND status='DRAFT' AND version=#{vehicle.version}") int updateDraft(@Param("vehicle")Vehicle vehicle);
 @Delete("DELETE FROM vehicle WHERE id=#{id} AND tenant_id=#{tenantId} AND status='DRAFT' AND version=#{version}") int deleteDraft(@Param("id")long id,@Param("tenantId")long tenantId,@Param("version")long version);
}
