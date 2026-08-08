package com.cargo.lead.event;

import com.cargo.common.event.AuditCreatedEvent;
import com.cargo.common.event.GraphResourceChangedEvent;
import com.cargo.lead.config.RabbitMqConfig;
import com.cargo.lead.repository.SalesLeadRepository;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 发布已提交的线索审计 Outbox，失败记录保留 NEW 供后续重试。 */
@Component
public class LeadAuditOutboxPublisher {
    private final SalesLeadRepository repository;
    private final RabbitTemplate rabbitTemplate;
    public LeadAuditOutboxPublisher(SalesLeadRepository repository, RabbitTemplate rabbitTemplate) {
        this.repository = repository; this.rabbitTemplate = rabbitTemplate;
    }
    @Scheduled(fixedDelayString = "${cargo.audit.publish-interval-ms:1000}")
    public void publish() {
        for (SalesLeadRepository.AuditOutboxRow row : repository.findPendingAuditOutbox(100)) {
            try {
                var lead = repository.find(row.resourceId(), row.tenantId()).orElse(null);
                rabbitTemplate.convertAndSend(RabbitMqConfig.EVENT_EXCHANGE, "audit.created", new AuditCreatedEvent(
                        row.eventId(), row.tenantId(), row.actorUserId(), "cargo-lead-service",
                        row.action(), "LEAD", String.valueOf(row.resourceId()), row.requestId(), "SUCCESS"));
                if (lead != null) {
                    rabbitTemplate.convertAndSend(
                            RabbitMqConfig.EVENT_EXCHANGE,
                            "graph.resource.changed",
                            new GraphResourceChangedEvent(
                                    row.eventId() + ":graph", row.tenantId(), "LEAD", row.resourceId(),
                                    lead.getOrganizationId(), lead.getAssigneeUserId(), lead.getStatus()
                            )
                    );
                }
                repository.markAuditOutboxPublished(row.id());
            } catch (Exception ignored) { }
        }
    }
}
