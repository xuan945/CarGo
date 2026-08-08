package com.cargo.permission.event;

import com.cargo.permission.config.RabbitMqConfig;
import com.cargo.permission.repository.PlatformAuditRepository;
import com.cargo.common.event.AuditCreatedEvent;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** 消费所有服务发布的统一审计事件，并依靠 event_id 保证至少一次投递下的幂等入库。 */
@Component
public class AuditEventListener {
    private final PlatformAuditRepository repository;
    public AuditEventListener(PlatformAuditRepository repository) { this.repository = repository; }
    @RabbitListener(queues = RabbitMqConfig.AUDIT_QUEUE)
    public void onAuditCreated(AuditCreatedEvent event) { repository.insertIgnore(event); }
}
