package com.cargo.permission.repository;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * permission_outbox_event 表访问
 *
 * 将权限目录变更与审计事件和业务事务一同提交，发布失败时保留待重试状态。
 */
@Mapper
public interface PermissionOutboxRepository {

    @Insert("""
            INSERT INTO permission_outbox_event (
                event_id, event_type, tenant_id, actor_user_id, action,
                resource_type, resource_id, request_id, outcome, catalog_version
            ) VALUES (
                #{eventId}, 'AUDIT_CREATED', #{tenantId}, #{actorUserId}, #{action},
                #{resourceType}, #{resourceId}, #{requestId}, #{outcome}, NULL
            )
            """)
    int createAudit(
            @Param("eventId") String eventId,
            @Param("tenantId") long tenantId,
            @Param("actorUserId") Long actorUserId,
            @Param("action") String action,
            @Param("resourceType") String resourceType,
            @Param("resourceId") String resourceId,
            @Param("requestId") String requestId,
            @Param("outcome") String outcome
    );

    @Insert("""
            INSERT INTO permission_outbox_event (
                event_id, event_type, tenant_id, catalog_version
            ) VALUES (
                #{eventId}, 'CATALOG_CHANGED', #{tenantId}, #{catalogVersion}
            )
            """)
    int createCatalogChanged(
            @Param("eventId") String eventId,
            @Param("tenantId") long tenantId,
            @Param("catalogVersion") long catalogVersion
    );

    @Insert("""
            INSERT INTO permission_outbox_event (
                event_id, event_type, tenant_id, resource_id, catalog_version
            ) VALUES (
                #{eventId}, 'POLICY_CHANGED', #{tenantId}, #{roleId}, #{roleVersion}
            )
            """)
    int createPolicyChanged(
            @Param("eventId") String eventId,
            @Param("tenantId") long tenantId,
            @Param("roleId") long roleId,
            @Param("roleVersion") long roleVersion
    );

    @Select("""
            SELECT id, event_id AS eventId, event_type AS eventType,
                   tenant_id AS tenantId, actor_user_id AS actorUserId,
                   action, resource_type AS resourceType, resource_id AS resourceId,
                   request_id AS requestId, outcome, catalog_version AS catalogVersion
            FROM permission_outbox_event
            WHERE status = 'NEW'
            ORDER BY id
            LIMIT #{limit}
            """)
    List<OutboxRow> findPending(@Param("limit") int limit);

    @Update("""
            UPDATE permission_outbox_event
            SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND status = 'NEW'
            """)
    int markPublished(@Param("id") long id);

    @Update("""
            UPDATE permission_outbox_event
            SET retry_count = retry_count + 1, last_error = #{lastError}
            WHERE id = #{id} AND status = 'NEW'
            """)
    int markFailed(@Param("id") long id, @Param("lastError") String lastError);

    /** 权限 Outbox 待发布记录，只承载发布所需字段。 */
    record OutboxRow(
            long id,
            String eventId,
            String eventType,
            long tenantId,
            Long actorUserId,
            String action,
            String resourceType,
            String resourceId,
            String requestId,
            String outcome,
            Long catalogVersion
    ) { }
}
