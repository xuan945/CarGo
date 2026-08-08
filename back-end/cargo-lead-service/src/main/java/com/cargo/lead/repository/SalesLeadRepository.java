package com.cargo.lead.repository;

import com.cargo.lead.entity.SalesLead;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** sales_lead、lead_follow_up 与审计数据访问，管理查询始终带租户边界。 */
@Mapper
public interface SalesLeadRepository {
    @Insert("""
            INSERT INTO sales_lead (
                tenant_id, organization_id, vehicle_id, vehicle_type, lead_type,
                contact_name_ciphertext, mobile_ciphertext, mobile_hash,
                appointment_at, status
            ) VALUES (
                #{tenantId}, #{organizationId}, #{vehicleId}, #{vehicleType}, #{leadType},
                #{contactNameCiphertext}, #{mobileCiphertext}, #{mobileHash},
                #{appointmentAt}, 'NEW'
            )
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int create(SalesLead lead);

    @Select("""
            SELECT id,
                   tenant_id AS tenantId,
                   organization_id AS organizationId,
                   vehicle_id AS vehicleId,
                   vehicle_type AS vehicleType,
                   lead_type AS leadType,
                   contact_name_ciphertext AS contactNameCiphertext,
                   mobile_ciphertext AS mobileCiphertext,
                   mobile_hash AS mobileHash,
                   appointment_at AS appointmentAt,
                   assignee_user_id AS assigneeUserId,
                   status,
                   version
            FROM sales_lead
            WHERE id = #{id} AND tenant_id = #{tenantId}
            """)
    Optional<SalesLead> find(@Param("id") long id, @Param("tenantId") long tenantId);

    @Select("""
            SELECT id,
                   tenant_id AS tenantId,
                   organization_id AS organizationId,
                   vehicle_id AS vehicleId,
                   vehicle_type AS vehicleType,
                   lead_type AS leadType,
                   contact_name_ciphertext AS contactNameCiphertext,
                   mobile_ciphertext AS mobileCiphertext,
                   mobile_hash AS mobileHash,
                   appointment_at AS appointmentAt,
                   assignee_user_id AS assigneeUserId,
                   status,
                   version
            FROM sales_lead
            WHERE tenant_id = #{tenantId}
              AND organization_id = #{organizationId}
              AND (#{status} IS NULL OR status = #{status})
              AND (#{assigneeUserId} IS NULL OR assignee_user_id = #{assigneeUserId})
            ORDER BY id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<SalesLead> list(
            @Param("tenantId") long tenantId,
            @Param("organizationId") long organizationId,
            @Param("status") String status,
            @Param("assigneeUserId") Long assigneeUserId,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Select("""
            SELECT COUNT(1)
            FROM sales_lead
            WHERE tenant_id = #{tenantId}
              AND organization_id = #{organizationId}
              AND (#{status} IS NULL OR status = #{status})
              AND (#{assigneeUserId} IS NULL OR assignee_user_id = #{assigneeUserId})
            """)
    long count(
            @Param("tenantId") long tenantId,
            @Param("organizationId") long organizationId,
            @Param("status") String status,
            @Param("assigneeUserId") Long assigneeUserId
    );

    @Update("""
            UPDATE sales_lead
            SET status = #{status}, version = version + 1
            WHERE id = #{id} AND tenant_id = #{tenantId} AND version = #{version}
            """)
    int updateStatus(
            @Param("id") long id,
            @Param("tenantId") long tenantId,
            @Param("status") String status,
            @Param("version") long version
    );

    @Update("""
            UPDATE sales_lead
            SET assignee_user_id = #{assignee}, version = version + 1
            WHERE id = #{id} AND tenant_id = #{tenantId} AND version = #{version}
            """)
    int assign(
            @Param("id") long id,
            @Param("tenantId") long tenantId,
            @Param("assignee") long assignee,
            @Param("version") long version
    );

    @Insert("""
            INSERT INTO lead_follow_up (
                lead_id, actor_user_id, from_status, to_status, content
            ) VALUES (
                #{leadId}, #{actorUserId}, #{fromStatus}, #{toStatus}, #{content}
            )
            """)
    int addFollowUp(
            @Param("leadId") long leadId,
            @Param("actorUserId") long actorUserId,
            @Param("fromStatus") String fromStatus,
            @Param("toStatus") String toStatus,
            @Param("content") String content
    );

    @Insert("""
            INSERT INTO lead_audit_log (
                tenant_id, actor_user_id, lead_id, action, request_id
            ) VALUES (
                #{tenantId}, #{actorUserId}, #{leadId}, #{action}, #{requestId}
            )
            """)
    int audit(
            @Param("tenantId") long tenantId,
            @Param("actorUserId") long actorUserId,
            @Param("leadId") long leadId,
            @Param("action") String action,
            @Param("requestId") String requestId
    );

    @Insert("""
            INSERT INTO lead_audit_outbox (
                event_id, tenant_id, actor_user_id, lead_id, action, request_id
            ) VALUES (#{eventId}, #{tenantId}, #{actorUserId}, #{leadId}, #{action}, #{requestId})
            """)
    int createAuditOutbox(
            @Param("eventId") String eventId,
            @Param("tenantId") long tenantId,
            @Param("actorUserId") Long actorUserId,
            @Param("leadId") long leadId,
            @Param("action") String action,
            @Param("requestId") String requestId
    );

    @Select("""
            SELECT id, event_id AS eventId, tenant_id AS tenantId, actor_user_id AS actorUserId,
                   lead_id AS resourceId, action, request_id AS requestId
            FROM lead_audit_outbox WHERE status = 'NEW' ORDER BY id LIMIT #{limit}
            """)
    List<AuditOutboxRow> findPendingAuditOutbox(@Param("limit") int limit);

    @Update("UPDATE lead_audit_outbox SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP(3) WHERE id = #{id} AND status = 'NEW'")
    int markAuditOutboxPublished(@Param("id") long id);

    record AuditOutboxRow(long id, String eventId, long tenantId, Long actorUserId,
                          long resourceId, String action, String requestId) { }
}
