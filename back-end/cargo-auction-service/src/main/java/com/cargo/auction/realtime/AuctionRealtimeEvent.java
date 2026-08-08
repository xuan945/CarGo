package com.cargo.auction.realtime;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 拍卖房间广播事件 DTO
 *
 * 用于 RabbitMQ 和 WebSocket 两段传输，不对应数据库表。
 * 不包含出价人、底价或卖方内部字段。
 *
 * - type：事件类型，取 AUCTION_STARTED、BID_ACCEPTED、AUCTION_EXTENDED 或 AUCTION_SETTLED。
 * - auctionId、amount、version、endAt、status：客户端重建公开竞拍快照所需的最小字段。
 * - occurredAt：服务端产生事件的时间。
 */
public record AuctionRealtimeEvent(
        String type,
        long auctionId,
        BigDecimal amount,
        long version,
        Instant endAt,
        String status,
        Instant occurredAt
) { }
