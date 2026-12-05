package com.cargo.lead.event;

import com.cargo.common.event.AuditCreatedEvent;
import com.cargo.common.event.GraphResourceChangedEvent;
import com.cargo.lead.config.RabbitMqConfig;
import com.cargo.lead.repository.SalesLeadRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 线索审计与图谱事件 Outbox 发布器
 *
 * 定期读取已经随业务事务提交的 NEW 事件，先投递统一审计事件，再按当前线索状态
 * 投递图谱资源快照。全部投递完成后才标记已发布；失败记录保留供下一轮重试。
 */
@Component
public class LeadAuditOutboxPublisher {
    private static final Logger LOGGER = LoggerFactory.getLogger(LeadAuditOutboxPublisher.class);

    private final SalesLeadRepository repository;
    private final RabbitTemplate rabbitTemplate;

    /** 创建线索 Outbox 发布器 */
    public LeadAuditOutboxPublisher(SalesLeadRepository repository, RabbitTemplate rabbitTemplate) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
    }

    /** 批量发布待处理事件，单条失败不阻塞同批其他事件 */
    @Scheduled(fixedDelayString = "${cargo.audit.publish-interval-ms:1000}")
    public void publish() {
        for (SalesLeadRepository.AuditOutboxRow row : repository.findPendingAuditOutbox(100)) {
            try {
                publishAuditEvent(row);
                publishGraphEvent(row);
                repository.markAuditOutboxPublished(row.id());
            } catch (RuntimeException exception) {
                // Outbox 保持 NEW 状态供后续重试，日志不得包含线索联系方式
                LOGGER.warn(
                        "Lead audit outbox publish failed: eventId={}, resourceId={}",
                        row.eventId(),
                        row.resourceId(),
                        exception
                );
            }
        }
    }

    /** 将一条 Outbox 记录转换为跨服务统一审计事件 */
    private void publishAuditEvent(SalesLeadRepository.AuditOutboxRow row) {
        AuditCreatedEvent event = new AuditCreatedEvent(
                row.eventId(),
                row.tenantId(),
                row.actorUserId(),
                "cargo-lead-service",
                row.action(),
                "LEAD",
                String.valueOf(row.resourceId()),
                row.requestId(),
                "SUCCESS"
        );
        rabbitTemplate.convertAndSend(
                RabbitMqConfig.EVENT_EXCHANGE,
                "audit.created",
                event
        );
    }

    /** 在线索仍存在时发布图谱所需的最新资源快照 */
    private void publishGraphEvent(SalesLeadRepository.AuditOutboxRow row) {
        repository.find(row.resourceId(), row.tenantId()).ifPresent(lead -> {
            GraphResourceChangedEvent event = new GraphResourceChangedEvent(
                    row.eventId() + ":graph",
                    row.tenantId(),
                    "LEAD",
                    row.resourceId(),
                    lead.getOrganizationId(),
                    lead.getAssigneeUserId(),
                    lead.getStatus()
            );
            rabbitTemplate.convertAndSend(
                    RabbitMqConfig.EVENT_EXCHANGE,
                    "graph.resource.changed",
                    event
            );
        });
    }
}
