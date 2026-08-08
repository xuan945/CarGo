package com.cargo.vehicle.event;

import com.cargo.common.event.AuditCreatedEvent;
import com.cargo.common.event.GraphResourceChangedEvent;
import com.cargo.vehicle.config.RabbitMqConfig;
import com.cargo.vehicle.repository.VehicleAuditRepository;
import com.cargo.vehicle.repository.PreOwnedVehicleRepository;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 发布已提交的车辆审计 Outbox，失败记录留待下轮重试。 */
@Component
public class VehicleAuditOutboxPublisher {
    private final VehicleAuditRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final PreOwnedVehicleRepository vehicleRepository;

    /** 创建车辆审计 Outbox 发布器。 */
    public VehicleAuditOutboxPublisher(
            VehicleAuditRepository repository,
            RabbitTemplate rabbitTemplate,
            PreOwnedVehicleRepository vehicleRepository
    ) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
        this.vehicleRepository = vehicleRepository;
    }

    /** 批量发布已提交的车辆审计事件。 */
    @Scheduled(fixedDelayString = "${cargo.audit.publish-interval-ms:1000}")
    public void publish() {
        for (VehicleAuditRepository.AuditOutboxRow row : repository.findPending(100)) {
            try {
                AuditCreatedEvent event = new AuditCreatedEvent(
                        row.eventId(), row.tenantId(), row.actorUserId(), "cargo-vehicle-service",
                        row.action(), row.resourceType(), String.valueOf(row.resourceId()),
                        row.requestId(), "SUCCESS"
                );
                rabbitTemplate.convertAndSend(RabbitMqConfig.EVENT_EXCHANGE, "audit.created", event);
                var vehicle = vehicleRepository.findById(row.resourceId(), row.tenantId()).orElse(null);
                if (vehicle != null) {
                    rabbitTemplate.convertAndSend(
                            RabbitMqConfig.EVENT_EXCHANGE,
                            "graph.resource.changed",
                            new GraphResourceChangedEvent(
                                    row.eventId() + ":graph", row.tenantId(), row.resourceType(),
                                    row.resourceId(), vehicle.getOrganizationId(), null, vehicle.getStatus()
                            )
                    );
                }
                repository.markPublished(row.id());
            } catch (Exception ignored) {
                // 发送失败保留 NEW 状态，由下一轮调度重试
            }
        }
    }
}
