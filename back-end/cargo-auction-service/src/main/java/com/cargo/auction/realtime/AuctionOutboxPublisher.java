package com.cargo.auction.realtime;

import com.cargo.auction.config.RabbitMqConfig;
import com.cargo.auction.entity.Auction;
import com.cargo.auction.repository.AuctionRepository;
import com.cargo.auction.repository.AuctionRepository.OutboxEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cargo.common.event.AuditCreatedEvent;
import com.cargo.common.event.GraphResourceChangedEvent;
import java.time.Instant;
import java.util.List;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 拍卖 Outbox 投递与实时事件发布器
 *
 * 轮询已提交事务的 Outbox 记录，将公开拍卖快照投递到 RabbitMQ。
 * 投递成功后才标记已发布，失败保留 NEW 状态供后续轮询重试。
 */
@Component
public class AuctionOutboxPublisher {
    private final AuctionRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 创建 Outbox 发布器
     * 注入数据库、消息客户端和 JSON 序列化器
     */
    public AuctionOutboxPublisher(
            AuctionRepository repository,
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 批量投递待发布拍卖事件
     * 固定短周期降低房间推送延迟，同时按批次限制数据库与 MQ 压力
     */
    @Scheduled(fixedDelayString = "${cargo.auction.scheduler-interval-ms:1000}")
    public void publishPendingEvents() {
        List<OutboxEvent> events = repository.findPendingOutbox(100);
        for (OutboxEvent event : events) {
            publish(event);
        }
    }

    /**
     * 发布单个 Outbox 事件
     * 只将可公开的实时事件投递到房间，其他领域事件仍由同一交换机提供给下游消费者
     */
    private void publish(OutboxEvent event) {
        try {
            Object payload = isRealtimeEvent(event.eventType())
                    ? toRealtimePayload(event)
                    : toDomainPayload(event);
            rabbitTemplate.convertAndSend(RabbitMqConfig.EVENT_EXCHANGE, event.eventType(), payload);
            repository.markOutboxPublished(event.id());
        } catch (Exception exception) {
            repository.incrementOutboxRetry(event.id());
        }
    }

    /** 判断事件是否属于 WebSocket 公共快照协议。 */
    private boolean isRealtimeEvent(String eventType) {
        return eventType.equals("auction.started")
                || eventType.equals("bid.accepted")
                || eventType.equals("auction.extended")
                || eventType.equals("auction.settled")
                || eventType.equals("auction.result.confirmed")
                || eventType.equals("auction.scheduled");
    }

    /**
     * 使用当前数据库快照构建安全广播载荷
     * 不复用原始 Outbox 载荷，防止内部出价人等字段意外进入 WebSocket 消息
     */
    private AuctionRealtimeEvent toRealtimePayload(OutboxEvent outboxEvent) {
        Auction auction = repository.findPublic(outboxEvent.aggregateId()).orElse(null);
        AuctionRealtimeEvent event = new AuctionRealtimeEvent(
                toClientEventType(outboxEvent.eventType()),
                outboxEvent.aggregateId(),
                auction == null ? null : auction.getCurrentPrice(),
                auction == null ? 0L : auction.getBidVersion(),
                auction == null ? null : auction.getEndAt(),
                auction == null ? "UNKNOWN" : auction.getStatus(),
                Instant.now()
        );
        return event;
    }

    /** 将非实时 Outbox JSON 还原为其稳定事件契约。 */
    private Object toDomainPayload(OutboxEvent event) throws Exception {
        if ("audit.created".equals(event.eventType())) {
            return objectMapper.readValue(event.payloadJson(), AuditCreatedEvent.class);
        }
        if ("graph.resource.changed".equals(event.eventType())) {
            return objectMapper.readValue(event.payloadJson(), GraphResourceChangedEvent.class);
        }
        return objectMapper.readTree(event.payloadJson());
    }

    /**
     * 映射领域事件为稳定的客户端协议事件类型
     */
    private String toClientEventType(String eventType) {
        return switch (eventType) {
            case "auction.started" -> "AUCTION_STARTED";
            case "bid.accepted" -> "BID_ACCEPTED";
            case "auction.extended" -> "AUCTION_EXTENDED";
            case "auction.settled", "auction.result.confirmed" -> "AUCTION_SETTLED";
            default -> "AUCTION_UPDATED";
        };
    }
}
