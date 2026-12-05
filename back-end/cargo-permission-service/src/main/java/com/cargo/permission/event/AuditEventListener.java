package com.cargo.permission.event;

import com.cargo.permission.config.RabbitMqConfig;
import com.cargo.permission.repository.PlatformAuditRepository;
import com.cargo.common.event.AuditCreatedEvent;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 平台统一审计事件消费者
 *
 * 消费各业务服务通过 Outbox 发布的 audit.created 事件，并依靠 event_id 唯一约束
 * 实现至少一次投递语义下的幂等写入。监听器不承载业务事务，也不修改原始事件。
 */
@Component
public class AuditEventListener {
    private final PlatformAuditRepository repository;
    /** 创建统一审计事件消费者 */
    public AuditEventListener(PlatformAuditRepository repository) {
        this.repository = repository;
    }

    /** 将审计事件幂等写入平台审计检索表 */
    @RabbitListener(queues = RabbitMqConfig.AUDIT_QUEUE)
    public void onAuditCreated(AuditCreatedEvent event) {
        repository.insertIgnore(event);
    }
}
