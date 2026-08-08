package com.cargo.vehicle.repository;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** vehicle_audit_log 与 vehicle_audit_outbox 数据访问。 */
@Mapper
public interface VehicleAuditRepository {
    @Insert("INSERT INTO vehicle_audit_log (tenant_id,actor_user_id,resource_type,resource_id,action,before_json,after_json,request_id) VALUES (#{tenantId},#{actorUserId},'PREOWNED',#{resourceId},'REPORT_REPLACED',CAST(#{beforeJson} AS JSON),CAST(#{afterJson} AS JSON),#{requestId})")
    int recordReportReplacement(@Param("tenantId")long tenantId,@Param("actorUserId")long actorUserId,@Param("resourceId")long resourceId,@Param("beforeJson")String beforeJson,@Param("afterJson")String afterJson,@Param("requestId")String requestId);
    @Insert("INSERT INTO vehicle_audit_outbox (event_id,tenant_id,actor_user_id,resource_type,resource_id,action,request_id) VALUES (#{eventId},#{tenantId},#{actorUserId},'PREOWNED',#{resourceId},'REPORT_REPLACED',#{requestId})")
    int createReportAuditOutbox(@Param("eventId")String eventId,@Param("tenantId")long tenantId,@Param("actorUserId")long actorUserId,@Param("resourceId")long resourceId,@Param("requestId")String requestId);
    @Select("SELECT id,event_id AS eventId,tenant_id AS tenantId,actor_user_id AS actorUserId,resource_type AS resourceType,resource_id AS resourceId,action,request_id AS requestId FROM vehicle_audit_outbox WHERE status='NEW' ORDER BY id LIMIT #{limit}")
    List<AuditOutboxRow> findPending(@Param("limit")int limit);
    @Update("UPDATE vehicle_audit_outbox SET status='PUBLISHED',published_at=CURRENT_TIMESTAMP(3) WHERE id=#{id} AND status='NEW'")
    int markPublished(@Param("id")long id);
    record AuditOutboxRow(long id,String eventId,long tenantId,Long actorUserId,String resourceType,long resourceId,String action,String requestId) { }
}
