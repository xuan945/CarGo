package com.cargo.auction.realtime;

import com.cargo.auction.entity.Auction;
import com.cargo.auction.token.AccessTokenVerifier.CurrentUser;
import com.cargo.common.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * 拍卖实时 WebSocket 消息处理器
 *
 * 接收客户端的 SUBSCRIBE 指令，返回当前权威快照并建立房间订阅。
 * 出价始终通过 HTTP 完成，本处理器不接受出价或任何状态修改消息。
 */
@Component
public class AuctionWebSocketHandler extends TextWebSocketHandler {
    public static final String CURRENT_USER_ATTRIBUTE = "auctionCurrentUser";

    private final ObjectMapper objectMapper;
    private final AuctionRoomBroker roomBroker;
    private final AuctionSubscriptionAuthorizer subscriptionAuthorizer;

    /**
     * 创建 WebSocket 文本消息处理器
     * 注入协议解析、房间管理和订阅授权组件
     */
    public AuctionWebSocketHandler(
            ObjectMapper objectMapper,
            AuctionRoomBroker roomBroker,
            AuctionSubscriptionAuthorizer subscriptionAuthorizer
    ) {
        this.objectMapper = objectMapper;
        this.roomBroker = roomBroker;
        this.subscriptionAuthorizer = subscriptionAuthorizer;
    }

    /**
     * 处理客户端订阅指令
     * 只接受 SUBSCRIBE 和正整数 auctionId，其他输入关闭连接
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        JsonNode command = objectMapper.readTree(message.getPayload());
        String type = command.path("type").asText();
        long auctionId = command.path("auctionId").asLong(0L);
        if (!"SUBSCRIBE".equals(type) || auctionId <= 0) {
            session.close(CloseStatus.BAD_DATA);
            return;
        }

        CurrentUser currentUser = (CurrentUser) session.getAttributes().get(CURRENT_USER_ATTRIBUTE);
        try {
            Auction auction = subscriptionAuthorizer.requireReadable(auctionId, currentUser);
            roomBroker.subscribe(auctionId, session);
            roomBroker.send(session, snapshot(auction));
        } catch (BusinessException exception) {
            session.close(CloseStatus.POLICY_VIOLATION);
        }
    }

    /**
     * 清理断开连接的全部房间订阅
     */
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        roomBroker.remove(session);
    }

    /**
     * 将数据库拍卖聚合转成公开的实时快照
     */
    private AuctionRealtimeEvent snapshot(Auction auction) {
        return new AuctionRealtimeEvent(
                "AUCTION_SNAPSHOT",
                auction.getId(),
                auction.getCurrentPrice(),
                auction.getBidVersion(),
                auction.getEndAt(),
                auction.getStatus(),
                Instant.now()
        );
    }
}
