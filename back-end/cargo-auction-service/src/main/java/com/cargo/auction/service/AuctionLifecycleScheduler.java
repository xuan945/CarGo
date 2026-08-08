package com.cargo.auction.service;

import com.cargo.auction.entity.Auction;
import com.cargo.auction.repository.AuctionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 拍卖生命周期调度器
 *
 * 周期性启动到时拍卖并触发到期结拍。所有状态写入均使用数据库条件更新或现有结拍幂等逻辑，
 * 多实例同时运行时只有一个实例能成功推进同一拍卖。
 */
@Component
public class AuctionLifecycleScheduler {
    private final AuctionRepository repository;
    private final BiddingEngine biddingEngine;
    private final AuctionService auctionService;
    private final ObjectMapper objectMapper;

    /**
     * 创建拍卖生命周期调度器
     * 注入状态仓储、Redis 状态同步、结拍服务和 Outbox 序列化器
     */
    public AuctionLifecycleScheduler(
            AuctionRepository repository,
            BiddingEngine biddingEngine,
            AuctionService auctionService,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.biddingEngine = biddingEngine;
        this.auctionService = auctionService;
        this.objectMapper = objectMapper;
    }

    /**
     * 启动开始时间已到的拍卖
     * 成功推进后刷新 Redis 快照并写入 Outbox 供所有 WebSocket 节点广播
     */
    @Scheduled(fixedDelayString = "${cargo.auction.scheduler-interval-ms:1000}")
    public void startDueAuctions() {
        Instant now = Instant.now();
        List<Auction> dueAuctions = repository.findScheduledToStart(now, 100);
        for (Auction auction : dueAuctions) {
            startOne(auction);
        }
    }

    /**
     * 结算结束时间已到的拍卖
     * 延时出价会更新数据库 endAt，因此每轮查询都以最新有效结束时间为准
     */
    @Scheduled(fixedDelayString = "${cargo.auction.scheduler-interval-ms:1000}")
    public void settleDueAuctions() {
        List<Auction> dueAuctions = repository.findDueForSettlement(Instant.now(), 100);
        for (Auction auction : dueAuctions) {
            settleOne(auction);
        }
    }

    /**
     * 条件更新一个待开始拍卖
     * 乐观竞争失败表示已经被其他实例启动，不视为错误
     */
    private void startOne(Auction auction) {
        if (repository.markRunning(auction.getId(), auction.getVersion()) != 1) {
            return;
        }
        Auction started = repository.findPublic(auction.getId()).orElse(null);
        if (started == null) {
            return;
        }
        biddingEngine.replaceState(started);
        writeOutbox(started);
    }

    /**
     * 通过现有幂等结拍服务推进一个到期拍卖
     * 并发结拍或延时导致的时间窗口变化由服务层安全处理
     */
    private void settleOne(Auction auction) {
        try {
            auctionService.settle(auction.getId(), "scheduler-" + UUID.randomUUID());
        } catch (Exception exception) {
            // 下轮继续扫描；结拍服务会对已完成或并发更新保持幂等
        }
    }

    /**
     * 记录拍卖启动后的可重试领域事件
     */
    private void writeOutbox(Auction auction) {
        try {
            repository.outbox(
                    UUID.randomUUID().toString(),
                    auction.getId(),
                    "auction.started",
                    objectMapper.writeValueAsString(auction)
            );
        } catch (Exception exception) {
            throw new IllegalStateException("拍卖启动事件序列化失败", exception);
        }
    }
}
