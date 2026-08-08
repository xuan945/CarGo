package com.cargo.auth.repository;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** auth_audit_outbox 数据访问。 */
@Mapper
public interface AuthAuditOutboxRepository {
    @Insert("INSERT INTO auth_audit_outbox(event_id,tenant_id,actor_user_id,action,resource_type,resource_id,request_id,outcome) VALUES(#{eventId},#{tenantId},#{actorUserId},#{action},#{resourceType},#{resourceId},#{requestId},#{outcome})")
    int create(@Param("eventId")String eventId,@Param("tenantId")long tenantId,@Param("actorUserId")Long actorUserId,@Param("action")String action,@Param("resourceType")String resourceType,@Param("resourceId")String resourceId,@Param("requestId")String requestId,@Param("outcome")String outcome);
    @Select("SELECT id,event_id AS eventId,tenant_id AS tenantId,actor_user_id AS actorUserId,action,resource_type AS resourceType,resource_id AS resourceId,request_id AS requestId,outcome FROM auth_audit_outbox WHERE status='NEW' ORDER BY id LIMIT #{limit}")
    List<Row> findPending(@Param("limit")int limit);
    @Update("UPDATE auth_audit_outbox SET status='PUBLISHED',published_at=CURRENT_TIMESTAMP(3) WHERE id=#{id} AND status='NEW'") int markPublished(@Param("id")long id);
    record Row(long id,String eventId,long tenantId,Long actorUserId,String action,String resourceType,String resourceId,String requestId,String outcome) { }
}
