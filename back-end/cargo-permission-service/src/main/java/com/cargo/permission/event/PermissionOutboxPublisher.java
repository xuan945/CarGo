package com.cargo.permission.event;

import com.cargo.common.event.AuditCreatedEvent;
import com.cargo.permission.config.RabbitMqConfig;
import com.cargo.permission.repository.PermissionOutboxRepository;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 权限中心 Outbox 事件发布器
 *
 * 发布成功后才标记记录完成；RabbitMQ 不可用时保留 NEW 状态并记录失败原因。
 */
@Component
public class PermissionOutboxPublisher {
    private static final int BATCH_SIZE = 100;
    private static final int ERROR_LIMIT = 500;
    private final PermissionOutboxRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;

    /** 创建权限 Outbox 发布器并注入消息客户端。 */
    public PermissionOutboxPublisher(
            PermissionOutboxRepository outboxRepository,
            RabbitTemplate rabbitTemplate
    ) {
        this.outboxRepository = outboxRepository;
        this.rabbitTemplate = rabbitTemplate;
    }

    /** 批量发布已提交的目录变更和审计事件。 */
    @Scheduled(fixedDelayString = "${cargo.permission.outbox-publish-interval-ms:1000}")
    public void publishPending() {
        for (PermissionOutboxRepository.OutboxRow row : outboxRepository.findPending(BATCH_SIZE)) {
            try {
                publish(row);
                outboxRepository.markPublished(row.id());
            } catch (RuntimeException exception) {
                outboxRepository.markFailed(row.id(), abbreviate(exception.getMessage()));
            }
        }
    }

    /** 根据事件类型构造稳定消息协议并发布到统一交换机。 */
    private void publish(PermissionOutboxRepository.OutboxRow row) {
        if ("AUDIT_CREATED".equals(row.eventType())) {
            AuditCreatedEvent event = new AuditCreatedEvent(
                    row.eventId(),
                    row.tenantId(),
                    row.actorUserId(),
                    "cargo-permission-service",
                    row.action(),
                    row.resourceType(),
                    row.resourceId(),
                    row.requestId(),
                    row.outcome()
            );
            rabbitTemplate.convertAndSend(RabbitMqConfig.EVENT_EXCHANGE, "audit.created", event);
            return;
        }
        if ("CATALOG_CHANGED".equals(row.eventType())) {
            rabbitTemplate.convertAndSend(
                    RabbitMqConfig.EVENT_EXCHANGE,
                    RabbitMqConfig.CATALOG_CHANGED_ROUTING_KEY,
                    new CatalogChangedEvent(row.catalogVersion())
            );
            return;
        }
        if ("POLICY_CHANGED".equals(row.eventType())) {
            rabbitTemplate.convertAndSend(
                    RabbitMqConfig.EVENT_EXCHANGE,
                    "policy.changed",
                    new PolicyChangedEvent(
                            row.tenantId(),
                            Long.parseLong(row.resourceId()),
                            row.catalogVersion()
                    )
            );
            return;
        }
        throw new IllegalStateException("未知权限 Outbox 事件类型：" + row.eventType());
    }

    /** 将异常摘要限制在数据库字段长度内，避免重试记录再次失败。 */
    private String abbreviate(String message) {
        String value = message == null ? "消息发布失败" : message;
        return value.length() <= ERROR_LIMIT ? value : value.substring(0, ERROR_LIMIT);
    }
}
