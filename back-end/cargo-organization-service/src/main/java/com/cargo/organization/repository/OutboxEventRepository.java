package com.cargo.organization.repository;

import com.cargo.organization.entity.OutboxEvent;
import java.util.List;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * outbox_event 表访问。
 *
 * 与组织业务写入处于同一数据库事务，用于可靠记录待投递的领域事件。
 * 本仓储只写事件，不负责直接发送 MQ 消息。
 */
@Mapper
public interface OutboxEventRepository {

    @Insert("""
            INSERT INTO outbox_event (event_id, tenant_id, event_type, aggregate_type, aggregate_id, payload, status)
            VALUES (#{eventId}, #{tenantId}, #{eventType}, #{aggregateType}, #{aggregateId}, #{payload}, 'PENDING')
            """)
    int create(
            @Param("eventId") String eventId,
            @Param("tenantId") long tenantId,
            @Param("eventType") String eventType,
            @Param("aggregateType") String aggregateType,
            @Param("aggregateId") long aggregateId,
            @Param("payload") String payload
    );

    @Select("""
            SELECT event_id, tenant_id, event_type, aggregate_type, aggregate_id, payload
            FROM outbox_event WHERE status = 'PENDING' ORDER BY id LIMIT #{limit}
            """)
    @ConstructorArgs({@Arg(column="event_id", javaType=String.class), @Arg(column="tenant_id", javaType=long.class),
            @Arg(column="event_type", javaType=String.class), @Arg(column="aggregate_type", javaType=String.class),
            @Arg(column="aggregate_id", javaType=long.class), @Arg(column="payload", javaType=String.class)})
    List<OutboxEvent> findPending(@Param("limit") int limit);

    @Update("UPDATE outbox_event SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP(3) WHERE event_id = #{eventId} AND status = 'PENDING'")
    int markPublished(@Param("eventId") String eventId);
}
