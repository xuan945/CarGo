package com.cargo.auction.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/**
 * 本实例拍卖房间会话管理器
 *
 * 保存 WebSocket 会话和其订阅拍卖 ID，并将已由 MQ 同步的公开事件发送给对应房间。
 * 不维护跨实例连接目录，也不承担身份或竞价规则校验。
 */
@Component
public class AuctionRoomBroker {
    private final ObjectMapper objectMapper;
    private final Map<Long, Set<WebSocketSession>> sessionsByAuction = new ConcurrentHashMap<>();

    /**
     * 创建房间会话管理器
     * 注入统一 JSON 序列化器以保持事件格式稳定
     */
    public AuctionRoomBroker(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 将会话加入一个拍卖房间
     * 同一会话重复订阅不会产生重复发送
     */
    public void subscribe(long auctionId, WebSocketSession session) {
        sessionsByAuction.computeIfAbsent(auctionId, ignored -> ConcurrentHashMap.newKeySet()).add(session);
    }

    /**
     * 清理断开的会话
     * 遍历房间集合避免连接残留导致内存增长
     */
    public void remove(WebSocketSession session) {
        sessionsByAuction.values().forEach(sessions -> sessions.remove(session));
    }

    /**
     * 向目标拍卖房间广播一个公开事件
     * 发送失败的会话会立即从房间清理
     */
    public void broadcast(AuctionRealtimeEvent event) {
        Set<WebSocketSession> sessions = sessionsByAuction.get(event.auctionId());
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        String payload = serialize(event);
        for (WebSocketSession session : sessions) {
            try {
                if (session.isOpen()) {
                    synchronized (session) {
                        session.sendMessage(new TextMessage(payload));
                    }
                } else {
                    sessions.remove(session);
                }
            } catch (IOException exception) {
                sessions.remove(session);
            }
        }
    }

    /**
     * 向刚订阅的单个会话返回权威快照
     * 快照只发送给请求方，不会影响房间内其他订阅者
     */
    public void send(WebSocketSession session, AuctionRealtimeEvent event) throws IOException {
        synchronized (session) {
            session.sendMessage(new TextMessage(serialize(event)));
        }
    }

    /**
     * 序列化事件为客户端协议 JSON
     * 序列化失败属于程序错误，不能静默丢弃事件
     */
    private String serialize(AuctionRealtimeEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (Exception exception) {
            throw new IllegalStateException("拍卖实时事件序列化失败", exception);
        }
    }
}
