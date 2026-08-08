package com.cargo.auth.event;

import com.cargo.auth.config.RabbitMqConfig;
import com.cargo.auth.repository.AuthAuditOutboxRepository;
import com.cargo.common.event.AuditCreatedEvent;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 发布认证审计 Outbox，失败记录保留并在后续轮询重试。 */
@Component
public class AuthAuditOutboxPublisher {
    private final AuthAuditOutboxRepository repository;
    private final RabbitTemplate rabbitTemplate;

    /** 创建认证审计 Outbox 发布器。 */
    public AuthAuditOutboxPublisher(
            AuthAuditOutboxRepository repository,
            RabbitTemplate rabbitTemplate
    ) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
    }

    /** 批量发布已提交的认证审计事件。 */
    @Scheduled(fixedDelayString = "${cargo.audit.publish-interval-ms:1000}")
    public void publish() {
        for (AuthAuditOutboxRepository.Row row : repository.findPending(100)) {
            try {
                AuditCreatedEvent event = new AuditCreatedEvent(
                        row.eventId(), row.tenantId(), row.actorUserId(), "cargo-auth-service",
                        row.action(), row.resourceType(), row.resourceId(), row.requestId(), row.outcome()
                );
                rabbitTemplate.convertAndSend(RabbitMqConfig.EVENT_EXCHANGE, "audit.created", event);
                repository.markPublished(row.id());
            } catch (Exception ignored) {
                // 发送失败保留 NEW 状态，由下一轮调度重试
            }
        }
    }
}
