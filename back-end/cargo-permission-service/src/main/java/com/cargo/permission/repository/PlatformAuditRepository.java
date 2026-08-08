package com.cargo.permission.repository;

import com.cargo.permission.dto.AuditLogPageResponse.Item;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Insert;
import com.cargo.common.event.AuditCreatedEvent;

/** platform_audit_log 只读访问，供平台与租户审计页面分页查询。 */
@Mapper
public interface PlatformAuditRepository {
    @Insert("""
            INSERT IGNORE INTO platform_audit_log (tenant_id, actor_user_id, source_service, action, resource_type, resource_id, request_id, outcome, event_id)
            VALUES (#{event.tenantId}, #{event.actorUserId}, #{event.sourceService}, #{event.action}, #{event.resourceType}, #{event.resourceId}, #{event.requestId}, #{event.outcome}, #{event.eventId})
            """)
    int insertIgnore(@Param("event") AuditCreatedEvent event);
    @Select("""
            SELECT id, actor_user_id AS actorUserId, source_service AS sourceService, action,
                   resource_type AS resourceType, resource_id AS resourceId, request_id AS requestId,
                   outcome, occurred_at AS occurredAt
            FROM platform_audit_log WHERE tenant_id = #{tenantId}
              AND (#{action} IS NULL OR action = #{action})
            ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}
            """)
    List<Item> findPage(@Param("tenantId") long tenantId, @Param("action") String action,
                        @Param("limit") int limit, @Param("offset") int offset);

    @Select("SELECT COUNT(1) FROM platform_audit_log WHERE tenant_id = #{tenantId} AND (#{action} IS NULL OR action = #{action})")
    long count(@Param("tenantId") long tenantId, @Param("action") String action);
}
