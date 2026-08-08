package com.cargo.auction.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ 拍卖实时事件消费者
 *
 * 每个服务实例消费自己的临时队列，并仅向本实例持有的 WebSocket 房间会话广播。
 * 消费者不更新拍卖状态，重复事件交给客户端按 version 去重。
 */
@Component
public class AuctionRealtimeEventListener {
    private final ObjectMapper objectMapper;
    private final AuctionRoomBroker roomBroker;

    /**
     * 创建实时事件消费者
     * 注入协议解析器和本地会话房间管理器
     */
    public AuctionRealtimeEventListener(ObjectMapper objectMapper, AuctionRoomBroker roomBroker) {
        this.objectMapper = objectMapper;
        this.roomBroker = roomBroker;
    }

    /**
     * 消费并广播 MQ 事件
     * 无法解析的消息直接丢弃，避免非实时领域消息阻塞队列
     */
    @RabbitListener(queues = "#{auctionRealtimeQueue.name}")
    public void onMessage(AuctionRealtimeEvent event) {
        roomBroker.broadcast(event);
    }
}
