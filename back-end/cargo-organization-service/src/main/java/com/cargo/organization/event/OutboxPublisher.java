package com.cargo.organization.event;

import com.cargo.organization.config.RabbitMqConfig;
import com.cargo.organization.entity.OutboxEvent;
import com.cargo.organization.repository.OutboxEventRepository;
import java.util.List;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cargo.common.event.AuditCreatedEvent;

/**
 * 组织服务 Outbox 事件发布器。
 *
 * 定时读取已提交事务中的 PENDING 事件，投递 RabbitMQ 后才更新为 PUBLISHED。
 * 发送失败保留 PENDING 状态，由下次调度重试。
 */
@Component
public class OutboxPublisher {
    private final OutboxEventRepository outboxEventRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public OutboxPublisher(OutboxEventRepository outboxEventRepository, RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${cargo.outbox.publish-interval-ms:1000}")
    public void publishPendingEvents() {
        // 从 outBox 里获取最多100条事件发布到 mq
        List<OutboxEvent> events = outboxEventRepository.findPending(100);
        for (OutboxEvent event : events) {
            // 发布到 mq 后记录状态
            try {
                Object payload = "audit.created".equals(event.getEventType())
                        ? objectMapper.readValue(event.getPayload(), AuditCreatedEvent.class)
                        : event;
                rabbitTemplate.convertAndSend(RabbitMqConfig.EVENT_EXCHANGE, event.getEventType(), payload);
                outboxEventRepository.markPublished(event.getEventId());
            } catch (Exception ignored) {
                // 保留 PENDING 状态，由后续轮询重试
            }
        }
    }
}
