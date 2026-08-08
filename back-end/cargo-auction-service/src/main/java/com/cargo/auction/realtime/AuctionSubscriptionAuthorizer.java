package com.cargo.auction.realtime;

import com.cargo.auction.client.PermissionClient;
import com.cargo.auction.entity.Auction;
import com.cargo.auction.repository.AuctionRepository;
import com.cargo.auction.token.AccessTokenVerifier.CurrentUser;
import com.cargo.common.exception.BusinessException;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 拍卖房间订阅授权器
 *
 * 匿名用户只可订阅公开状态拍卖；卖方管理中的非公开拍卖必须通过组织范围授权。
 * 本类不建立 WebSocket 会话，也不处理消息广播。
 */
@Component
public class AuctionSubscriptionAuthorizer {
    private static final Set<String> PUBLIC_STATUSES = Set.of(
            "SCHEDULED", "RUNNING", "SETTLING", "SUCCESS", "FAILED", "CANCELLED"
    );

    private final AuctionRepository repository;
    private final PermissionClient permissionClient;

    /**
     * 创建房间订阅授权器
     * 读取拍卖公开状态，并在需要时委托权限中心进行组织范围校验
     */
    public AuctionSubscriptionAuthorizer(
            AuctionRepository repository,
            PermissionClient permissionClient
    ) {
        this.repository = repository;
        this.permissionClient = permissionClient;
    }

    /**
     * 校验订阅者是否能读取目标拍卖
     * 成功时返回用于构造实时快照的当前权威聚合
     */
    public Auction requireReadable(long auctionId, CurrentUser currentUser) {
        Auction auction = repository.findPublic(auctionId).orElseThrow(this::notFound);
        if (PUBLIC_STATUSES.contains(auction.getStatus())) {
            return auction;
        }
        boolean managedRead = currentUser != null
                && currentUser.tenantId() == auction.getTenantId()
                && permissionClient.allowed(currentUser, "auction:read", auction.getOrganizationId());
        if (!managedRead) {
            throw notFound();
        }
        return auction;
    }

    /**
     * 构造不暴露资源可见性的未找到异常
     */
    private BusinessException notFound() {
        return new BusinessException("AUCTION_NOT_FOUND", "拍卖不存在", HttpStatus.NOT_FOUND);
    }
}
