package com.cargo.flashsale.repository;

import com.cargo.flashsale.dto.FlashSaleOrderEvent;
import com.cargo.flashsale.entity.FlashSaleCampaign;
import java.util.Optional;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/** 秒杀活动和异步订单持久化边界 */
@Mapper
public interface FlashSaleRepository {
    @Insert("INSERT INTO flash_sale_campaign(tenant_id,organization_id,vehicle_id,title,fixed_price,total_stock,start_at,end_at,status,created_by) VALUES(#{tenantId},#{organizationId},#{vehicleId},#{title},#{fixedPrice},#{totalStock},#{startAt},#{endAt},#{status},#{createdBy})")
    @Options(useGeneratedKeys=true,keyProperty="id") void createCampaign(FlashSaleCampaign campaign);
    @Select("SELECT id,tenant_id tenantId,organization_id organizationId,vehicle_id vehicleId,title,fixed_price fixedPrice,total_stock totalStock,sold_stock soldStock,start_at startAt,end_at endAt,status,version,created_by createdBy FROM flash_sale_campaign WHERE id=#{id}")
    Optional<FlashSaleCampaign> findCampaign(long id);
    @Select("SELECT id,tenant_id tenantId,organization_id organizationId,vehicle_id vehicleId,title,fixed_price fixedPrice,total_stock totalStock,sold_stock soldStock,start_at startAt,end_at endAt,status,version,created_by createdBy FROM flash_sale_campaign WHERE status='PUBLISHED' AND end_at>CURRENT_TIMESTAMP(3) ORDER BY start_at,id LIMIT 100")
    List<FlashSaleCampaign> findActiveCampaigns();
    @Select("""
            <script>
            SELECT id, tenant_id tenantId, organization_id organizationId, vehicle_id vehicleId,
                   title, fixed_price fixedPrice, total_stock totalStock, sold_stock soldStock,
                   start_at startAt, end_at endAt, status, version, created_by createdBy
            FROM flash_sale_campaign
            WHERE tenant_id = #{tenantId}
              AND organization_id IN
              <foreach collection="organizationIds" item="organizationId" open="(" separator="," close=")">
                #{organizationId}
              </foreach>
            ORDER BY id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<FlashSaleCampaign> listManaged(
            @Param("tenantId") long tenantId,
            @Param("organizationIds") List<Long> organizationIds,
            @Param("limit") int limit,
            @Param("offset") int offset
    );
    @Update("UPDATE flash_sale_campaign SET title=#{title},fixed_price=#{fixedPrice},total_stock=#{totalStock},start_at=#{startAt},end_at=#{endAt},version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND status='DRAFT' AND sold_stock=0 AND version=#{version}")
    int updateDraft(FlashSaleCampaign campaign);
    @Update("UPDATE flash_sale_campaign SET status='PUBLISHED',version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND status='DRAFT' AND version=#{version}")
    int publish(@Param("id") long id,@Param("tenantId") long tenantId,@Param("version") long version);
    @Update("UPDATE flash_sale_campaign SET status='DRAFT',version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} AND status='PUBLISHED' AND sold_stock=0 AND version=#{version}")
    int unpublish(@Param("id") long id,@Param("tenantId") long tenantId,@Param("version") long version);
    @Delete("DELETE FROM flash_sale_campaign WHERE id=#{id} AND tenant_id=#{tenantId} AND status='DRAFT' AND sold_stock=0")
    int deleteDraft(@Param("id") long id,@Param("tenantId") long tenantId);
    @Insert("INSERT IGNORE INTO flash_sale_order(order_no,campaign_id,customer_user_id,fixed_price,status) VALUES(#{orderNo},#{campaignId},#{customerUserId},#{fixedPrice},'RESERVED')")
    int insertOrder(FlashSaleOrderEvent event);
    @Update("UPDATE flash_sale_campaign SET sold_stock=sold_stock+1,version=version+1 WHERE id=#{id} AND sold_stock<total_stock")
    int increaseSoldStock(long id);
    @Select("SELECT order_no orderNo,campaign_id campaignId,fixed_price fixedPrice,status,created_at createdAt FROM flash_sale_order WHERE campaign_id=#{campaignId} ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}")
    List<com.cargo.flashsale.dto.FlashSaleOrderRecordResponse> listOrders(@Param("campaignId") long campaignId,@Param("limit") int limit,@Param("offset") int offset);
    @Select("SELECT COUNT(1) FROM flash_sale_order WHERE campaign_id=#{campaignId}")
    long countOrders(@Param("campaignId") long campaignId);
}
