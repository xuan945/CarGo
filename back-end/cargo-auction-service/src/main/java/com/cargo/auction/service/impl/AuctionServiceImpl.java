package com.cargo.auction.service.impl;

import com.cargo.auction.client.AuthAccountClient;
import com.cargo.auction.client.OrganizationMembershipClient;
import com.cargo.auction.client.PermissionClient;
import com.cargo.auction.client.VehicleScopeClient;
import com.cargo.auction.dto.AuctionPageResponse;
import com.cargo.auction.dto.AbacDataScope;
import com.cargo.auction.dto.OrganizationAbacContext;
import com.cargo.auction.dto.AuctionBidPageResponse;
import com.cargo.auction.dto.AuctionResponse;
import com.cargo.auction.dto.BidResponse;
import com.cargo.auction.dto.ConfirmAuctionResultRequest;
import com.cargo.auction.dto.CreateAuctionRequest;
import com.cargo.auction.dto.PlaceBidRequest;
import com.cargo.auction.dto.ScheduleAuctionRequest;
import com.cargo.auction.dto.UpdateAuctionRequest;
import com.cargo.auction.dto.VersionRequest;
import com.cargo.auction.entity.Auction;
import com.cargo.auction.repository.AuctionRepository;
import com.cargo.auction.service.AuctionService;
import com.cargo.auction.service.BiddingEngine;
import com.cargo.auction.service.BiddingEngine.BidDecision;
import com.cargo.auction.token.AccessTokenVerifier.CurrentUser;
import com.cargo.common.exception.BusinessException;
import com.cargo.common.event.AuditCreatedEvent;
import com.cargo.common.event.GraphResourceChangedEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 二手车拍卖业务实现
 *
 * 负责拍卖管理状态机、卖方范围授权、Redis Lua 竞价、
 * 卖方成员回避、数据库快照、结拍、成交确认、审计和 Outbox 写入。
 */
@Service
public class AuctionServiceImpl implements AuctionService {
    private static final Set<String> PUBLIC_STATUSES = Set.of(
            "SCHEDULED", "RUNNING", "SETTLING", "SUCCESS", "FAILED", "CANCELLED", "SETTLED"
    );
    private static final Set<String> STATUSES = Set.of(
            "DRAFT", "PENDING_REVIEW", "SCHEDULED", "RUNNING",
            "SETTLING", "SUCCESS", "FAILED", "CANCELLED", "ENDED", "SETTLED"
    );

    private final AuctionRepository repository;
    private final VehicleScopeClient vehicleScopeClient;
    private final PermissionClient permissionClient;
    private final OrganizationMembershipClient organizationMembershipClient;
    private final AuthAccountClient authAccountClient;
    private final BiddingEngine biddingEngine;
    private final ObjectMapper objectMapper;

    /** 创建拍卖业务服务。 */
    public AuctionServiceImpl(
            AuctionRepository repository,
            VehicleScopeClient vehicleScopeClient,
            PermissionClient permissionClient,
            OrganizationMembershipClient organizationMembershipClient,
            AuthAccountClient authAccountClient,
            BiddingEngine biddingEngine,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.vehicleScopeClient = vehicleScopeClient;
        this.permissionClient = permissionClient;
        this.organizationMembershipClient = organizationMembershipClient;
        this.authAccountClient = authAccountClient;
        this.biddingEngine = biddingEngine;
        this.objectMapper = objectMapper;
    }

    /** 根据已发布二手车车源创建草稿拍卖。 */
    @Override
    @Transactional
    public AuctionResponse create(CurrentUser user, CreateAuctionRequest request, String requestId) {
        validateRules(
                request.startAt(),
                request.endAt(),
                request.startingPrice(),
                request.reservePrice()
        );
        VehicleScopeClient.Scope scope = vehicleScopeClient.requirePublished(request.preOwnedVehicleId());
        if (scope.tenantId() != user.tenantId()) {
            throw notFound();
        }
        requireInheritedVehicleScope(user, "auction:create", scope.organizationId());

        Auction auction = new Auction();
        auction.setTenantId(scope.tenantId());
        auction.setOrganizationId(scope.organizationId());
        auction.setPreOwnedVehicleId(scope.preOwnedVehicleId());
        auction.setAuctionNo(nextAuctionNo());
        auction.setStartingPrice(request.startingPrice());
        auction.setReservePrice(request.reservePrice());
        auction.setMinIncrement(request.minIncrement());
        auction.setStartAt(request.startAt());
        auction.setEndAt(request.endAt());
        auction.setExtensionThresholdSec(request.extensionThresholdSeconds());
        auction.setExtensionSec(request.extensionSeconds());
        auction.setCreatedBy(user.userId());
        try {
            repository.create(auction);
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(
                    "ACTIVE_AUCTION_EXISTS",
                    "该二手车车源已存在未完结拍卖",
                    HttpStatus.CONFLICT
            );
        }
        Auction created = requireManaged(auction.getId(), user.tenantId());
        audit(created, user.userId(), "CREATE", requestId, null, created);
        return toResponse(created, user, true);
    }

    /** 编辑未提交审核的拍卖规则。 */
    @Override
    @Transactional
    public AuctionResponse update(
            CurrentUser user,
            long id,
            UpdateAuctionRequest request,
            String requestId
    ) {
        validateRules(request.startAt(), request.endAt(), request.startingPrice(), request.reservePrice());
        Auction before = requireManaged(id, user.tenantId());
        requireInheritedVehicleScope(user, "auction:update", before.getOrganizationId());
        before.setStartAt(request.startAt());
        before.setEndAt(request.endAt());
        before.setStartingPrice(request.startingPrice());
        before.setReservePrice(request.reservePrice());
        before.setMinIncrement(request.minIncrement());
        before.setExtensionThresholdSec(request.extensionThresholdSeconds());
        before.setExtensionSec(request.extensionSeconds());
        before.setVersion(request.version());
        if (repository.updateDraft(before) != 1) {
            throw versionConflict();
        }
        Auction after = requireManaged(id, user.tenantId());
        audit(after, user.userId(), "UPDATE", requestId, before, after);
        return toResponse(after, user, true);
    }

    /** 直接发布草稿拍卖，不经过提交和审核状态。 */
    @Override
    @Transactional
    public AuctionResponse publish(
            CurrentUser user,
            long id,
            VersionRequest request,
            String requestId
    ) {
        Auction before = requireManaged(id, user.tenantId());
        requireInheritedVehicleScope(user, "auction:publish", before.getOrganizationId());
        if (repository.publish(id, user.tenantId(), user.userId(), request.version()) != 1) {
            throw versionConflict();
        }
        vehicleScopeClient.changeAuctionStatus(
                before.getPreOwnedVehicleId(),
                before.getTenantId(),
                "AUCTIONING"
        );
        Auction after = requireManaged(id, user.tenantId());
        biddingEngine.replaceState(after);
        audit(after, user.userId(), "PUBLISH", requestId, before, after);
        outbox(after.getId(), "auction.published", after);
        return toResponse(after, user, true);
    }

    /** 将尚未成交的已发布拍卖下架回草稿。 */
    @Override
    @Transactional
    public AuctionResponse unpublish(CurrentUser user, long id, VersionRequest request, String requestId) {
        Auction before = requireManaged(id, user.tenantId());
        requireInheritedVehicleScope(user, "auction:unpublish", before.getOrganizationId());
        if (repository.unpublish(id, user.tenantId(), request.version()) != 1) {
            throw versionConflict();
        }
        vehicleScopeClient.changeAuctionStatus(
                before.getPreOwnedVehicleId(),
                before.getTenantId(),
                "PUBLISHED"
        );
        Auction after = requireManaged(id, user.tenantId());
        biddingEngine.replaceState(after);
        audit(after, user.userId(), "UNPUBLISH", requestId, before, after);
        outbox(after.getId(), "auction.unpublished", after);
        return toResponse(after, user, true);
    }

    /** 删除从未发布的拍卖草稿。 */
    @Override
    @Transactional
    public void delete(CurrentUser user, long id, String requestId) {
        Auction before = requireManaged(id, user.tenantId());
        requireInheritedVehicleScope(user, "auction:delete", before.getOrganizationId());
        if (repository.deleteDraft(id, user.tenantId()) != 1) {
            throw versionConflict();
        }
        audit(before, user.userId(), "DELETE", requestId, before, null);
        outbox(before.getId(), "auction.deleted", before);
    }

    /** 审核通过并排期，创建人和提交人不得审核自己的拍卖。 */
    @Override
    @Transactional
    public AuctionResponse schedule(
            CurrentUser user,
            long id,
            ScheduleAuctionRequest request,
            String requestId
    ) {
        Auction before = requireManaged(id, user.tenantId());
        requireInheritedVehicleScope(user, "auction:schedule", before.getOrganizationId());
        boolean selfReview = before.getCreatedBy().equals(user.userId())
                || before.getSubmittedBy() != null && before.getSubmittedBy().equals(user.userId());
        if (selfReview) {
            throw new BusinessException(
                    "SELF_REVIEW_FORBIDDEN",
                    "不得审核或排期自己提交的拍卖",
                    HttpStatus.FORBIDDEN
            );
        }
        validateWindow(request.startAt(), request.endAt());
        try {
            if (repository.schedule(
                    id,
                    user.tenantId(),
                    user.userId(),
                    request.startAt(),
                    request.endAt(),
                    request.version()
            ) != 1) {
                throw versionConflict();
            }
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(
                    "ACTIVE_AUCTION_EXISTS",
                    "该二手车车源已存在排期或进行中拍卖",
                    HttpStatus.CONFLICT
            );
        }
        Auction after = requireManaged(id, user.tenantId());
        biddingEngine.replaceState(after);
        audit(after, user.userId(), "SCHEDULE", requestId, before, after);
        outbox(after.getId(), "auction.scheduled", after);
        return toResponse(after, user, true);
    }

    /** 返回公开拍卖快照，授权卖方可额外查看保留价。 */
    @Override
    public AuctionResponse detail(CurrentUser user, long id) {
        Auction auction = repository.findPublic(id).orElseThrow(this::notFound);
        boolean managedRead = canReadManagedAuction(user, auction);
        if (!PUBLIC_STATUSES.contains(auction.getStatus()) && !managedRead) {
            throw notFound();
        }
        boolean showReserve = managedRead;
        return toResponse(auction, user, showReserve);
    }

    /** 分页查询卖方组织的拍卖管理列表。 */
    @Override
    public AuctionPageResponse list(
            CurrentUser user,
            Long organizationId,
            String status,
            int page,
            int pageSize
    ) {
        int normalizedPage = Math.max(page, 1);
        int normalizedPageSize = Math.min(Math.max(pageSize, 1), 100);
        String normalizedStatus = normalizeStatus(status);
        boolean managedList = organizationId != null;
        if (managedList && user == null) {
            throw new BusinessException("UNAUTHENTICATED", "未登录或令牌无效", HttpStatus.UNAUTHORIZED);
        }
        if (!managedList && normalizedStatus != null && !PUBLIC_STATUSES.contains(normalizedStatus)) {
            throw badRequest("INVALID_PUBLIC_AUCTION_STATUS", "公开列表不支持该拍卖状态");
        }

        List<Auction> auctions;
        long total;
        boolean showReserve = false;
        if (managedList) {
            AbacDataScope scope = requireInheritedVehicleScope(user, "auction:read", null);
            if (!scope.organizationIds().contains(organizationId)) {
                throw denied();
            }
            showReserve = true;
            auctions = repository.list(
                    user.tenantId(),
                    scope.organizationIds(),
                    normalizedStatus,
                    normalizedPageSize,
                    (normalizedPage - 1) * normalizedPageSize
            );
            total = repository.count(
                    user.tenantId(), scope.organizationIds(), normalizedStatus);
        } else {
            auctions = repository.listPublic(
                    normalizedStatus,
                    normalizedPageSize,
                    (normalizedPage - 1) * normalizedPageSize
            );
            total = repository.countPublic(normalizedStatus);
        }
        boolean revealReserve = showReserve;
        List<AuctionResponse> items = auctions.stream()
                .map(auction -> toResponse(auction, user, revealReserve))
                .toList();
        return new AuctionPageResponse(items, total, normalizedPage, normalizedPageSize);
    }

    /** 通过 Redis Lua 原子接受出价，成功后幂等持久化快照和事件。 */
    @Override
    @Transactional
    public BidResponse bid(
            CurrentUser user,
            long id,
            String idempotencyKey,
            PlaceBidRequest request,
            String requestId
    ) {
        // 后台用户必须通过 RBAC；独立外部交易用户以有效 CUSTOMER 令牌参与公开竞拍
        if (!user.externalCustomer()) {
            permissionClient.require(user, "auction_bid:bid", null);
            authAccountClient.requireActive(user.userId());
        }
        Auction auction = repository.findPublic(id).orElseThrow(this::notFound);
        if (!user.externalCustomer() && organizationMembershipClient.isActiveMember(
                auction.getTenantId(),
                auction.getOrganizationId(),
                user.userId()
        )) {
            throw new BusinessException(
                    "SELLER_MEMBER_CANNOT_BID",
                    "卖方组织成员不得竞拍本方标的",
                    HttpStatus.FORBIDDEN
            );
        }
        Instant acceptedAt = Instant.now();
        String proposedBidNo = nextBidNo();
        BidDecision decision = biddingEngine.place(
                auction,
                user.userId(),
                request.amount(),
                idempotencyKey,
                proposedBidNo,
                acceptedAt
        );
        int inserted = repository.insertBid(
                id,
                decision.bidNo(),
                user.userId(),
                decision.amount(),
                decision.version(),
                idempotencyKey,
                decision.acceptedAt()
        );
        repository.updateBidSnapshot(
                id,
                decision.amount(),
                user.userId(),
                decision.version(),
                decision.endAt()
        );
        if ("SCHEDULED".equals(auction.getStatus()) && !decision.replayed()) {
            // Lua 在无人调度的极短窗口内也会启动拍卖，补发启动事件保证房间状态完整
            outbox(id, "auction.started", auction);
        }
        BidEvent event = new BidEvent(
                decision.bidNo(),
                id,
                user.userId(),
                decision.amount(),
                decision.version(),
                decision.endAt(),
                decision.acceptedAt()
        );
        outbox(decision.bidNo() + ":accepted", id, "bid.accepted", event);
        if (decision.extended()) {
            outbox(decision.bidNo() + ":extended", id, "auction.extended", event);
        }
        if (inserted == 1) {
            audit(
                    auction,
                    user.userId(),
                    "BID_ACCEPTED",
                    requestId,
                    null,
                    new BidAudit(decision.bidNo(), decision.amount(), decision.version())
            );
        }
        return new BidResponse(
                decision.bidNo(),
                id,
                decision.amount(),
                decision.version(),
                decision.endAt(),
                true,
                decision.extended()
        );
    }

    /** 读取拍卖交易流水，仅允许拥有出价记录读取权限的后台用户。 */
    @Override
    public AuctionBidPageResponse listBids(CurrentUser user, long id, int page, int pageSize) {
        if (user.externalCustomer()) {
            throw new BusinessException("POLICY_DENIED", "外部交易用户无权读取出价记录", HttpStatus.FORBIDDEN);
        }
        Auction auction = requireManaged(id, user.tenantId());
        AbacDataScope scope = requireInheritedVehicleScope(
                user, "auction_bid:read", auction.getOrganizationId());
        int normalizedPage = Math.max(page, 1);
        int normalizedPageSize = Math.min(Math.max(pageSize, 1), 100);
        return new com.cargo.auction.dto.AuctionBidPageResponse(
                repository.listBids(id, normalizedPageSize, (normalizedPage - 1) * normalizedPageSize),
                repository.countBids(id), normalizedPage, normalizedPageSize
        );
    }

    /** 到期后幂等结拍，达到保留价时进入待卖方确认状态。 */
    @Override
    @Transactional
    public AuctionResponse settle(long id, String requestId) {
        Auction before = repository.findPublic(id).orElseThrow(this::notFound);
        if (Set.of("SUCCESS", "FAILED", "CANCELLED").contains(before.getStatus())) {
            return toResponse(before, null, false);
        }
        if (Instant.now().isBefore(before.getEndAt())) {
            throw new BusinessException("AUCTION_NOT_ENDED", "拍卖尚未到结束时间", HttpStatus.CONFLICT);
        }
        boolean reserveReached = before.getCurrentBidderId() != null
                && before.getCurrentPrice().compareTo(before.getReservePrice()) >= 0;
        String targetStatus = reserveReached ? "SETTLING" : "FAILED";
        if (repository.beginSettlement(id, targetStatus, before.getVersion()) != 1) {
            Auction concurrent = repository.findPublic(id).orElseThrow(this::notFound);
            if (Set.of("SETTLING", "SUCCESS", "FAILED", "CANCELLED").contains(concurrent.getStatus())) {
                return toResponse(concurrent, null, false);
            }
            throw versionConflict();
        }
        Instant settledAt = Instant.now();
        repository.createSettlement(
                id,
                reserveReached ? before.getCurrentBidderId() : null,
                before.getCurrentPrice(),
                reserveReached ? "SUCCESS" : "FAILED",
                settledAt
        );
        vehicleScopeClient.changeAuctionStatus(
                before.getPreOwnedVehicleId(),
                before.getTenantId(),
                "PUBLISHED"
        );
        Auction after = repository.findPublic(id).orElseThrow(this::notFound);
        biddingEngine.replaceState(after);
        audit(after, null, "SETTLE", requestId, before, after);
        outbox(id, "auction.settled", after);
        return toResponse(after, null, false);
    }

    /** 卖方确认或拒绝达到保留价的结拍结果。 */
    @Override
    @Transactional
    public AuctionResponse confirm(
            CurrentUser user,
            long id,
            ConfirmAuctionResultRequest request,
            String requestId
    ) {
        Auction before = requireManaged(id, user.tenantId());
        requireInheritedVehicleScope(user, "auction:confirm", before.getOrganizationId());
        String status = request.accepted() ? "SUCCESS" : "FAILED";
        if (repository.confirmResult(id, user.tenantId(), status, request.version()) != 1) {
            throw versionConflict();
        }
        repository.confirmSettlement(id, status, Instant.now());
        Auction after = requireManaged(id, user.tenantId());
        biddingEngine.replaceState(after);
        audit(after, user.userId(), "CONFIRM_RESULT", requestId, before, after);
        outbox(id, "auction.result.confirmed", after);
        return toResponse(after, user, true);
    }

    /** 校验拍卖时间窗口与保留价。 */
    private void validateRules(
            Instant startAt,
            Instant endAt,
            BigDecimal startingPrice,
            BigDecimal reservePrice
    ) {
        validateWindow(startAt, endAt);
        if (reservePrice.compareTo(startingPrice) < 0) {
            throw badRequest("INVALID_RESERVE_PRICE", "保留价不得低于起拍价");
        }
    }

    /** 校验拍卖结束时间必须晚于开始时间。 */
    private void validateWindow(Instant startAt, Instant endAt) {
        if (!endAt.isAfter(startAt)) {
            throw badRequest("INVALID_AUCTION_WINDOW", "拍卖结束时间必须晚于开始时间");
        }
    }

    /** 将拍卖实体转换为安全响应，不暴露其他出价人身份。 */
    private AuctionResponse toResponse(Auction auction, CurrentUser user, boolean showReserve) {
        boolean leading = user != null
                && auction.getCurrentBidderId() != null
                && auction.getCurrentBidderId().equals(user.userId());
        return new AuctionResponse(
                auction.getId(),
                auction.getAuctionNo(),
                auction.getPreOwnedVehicleId(),
                auction.getOrganizationId(),
                auction.getAuctionType(),
                auction.getStartingPrice(),
                showReserve ? auction.getReservePrice() : null,
                auction.getMinIncrement(),
                auction.getCurrentPrice(),
                auction.getStartAt(),
                auction.getEndAt(),
                auction.getExtensionThresholdSec(),
                auction.getExtensionSec(),
                auction.getStatus(),
                auction.getBidVersion(),
                auction.getVersion(),
                leading
        );
    }

    /** 查询租户边界内的拍卖。 */
    private Auction requireManaged(long id, long tenantId) {
        return repository.findManaged(id, tenantId).orElseThrow(this::notFound);
    }

    /** 判断后台用户能否按父车源范围读取拍卖。 */
    private boolean canReadManagedAuction(CurrentUser user, Auction auction) {
        if (user == null || user.tenantId() != auction.getTenantId()) {
            return false;
        }
        try {
            AbacDataScope scope = requireInheritedVehicleScope(
                    user, "auction:read", auction.getOrganizationId());
            return true;
        } catch (BusinessException exception) {
            if ("POLICY_DENIED".equals(exception.getCode())) {
                return false;
            }
            throw exception;
        }
    }

    /**
     * 按二手车父实体的 ABAC 规则校验拍卖目标
     *
     * auction 是 pre_owned_vehicle 的子实体，列表、详情和管理操作均继承
     * 父车源的组织范围，避免子表只按创建组织精确匹配而丢失下级可见性
     */
    private AbacDataScope requireInheritedVehicleScope(
            CurrentUser user,
            String action,
            Long targetOrganizationId
    ) {
        OrganizationAbacContext context = organizationMembershipClient.getAbacContext(
                user.tenantId(),
                user.userId()
        );
        permissionClient.require(user, action, context.organizationId());
        AbacDataScope scope = permissionClient.resolveInheritedScope(
                user,
                "pre_owned_vehicle",
                context,
                null
        );
        if (targetOrganizationId != null && !scope.organizationIds().contains(targetOrganizationId)) {
            throw denied();
        }
        return scope;
    }

    /** 返回统一的 ABAC 数据范围拒绝错误。 */
    private BusinessException denied() {
        return new BusinessException(
                "POLICY_DENIED",
                "当前用户没有访问关联二手车源数据的权限",
                HttpStatus.FORBIDDEN
        );
    }

    /** 规范化并校验列表状态筛选值。 */
    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(normalized)) {
            throw badRequest("INVALID_AUCTION_STATUS", "拍卖状态不合法");
        }
        return normalized;
    }

    /** 写入不可变拍卖操作审计记录。 */
    private void audit(
            Auction auction,
            Long actorUserId,
            String action,
            String requestId,
            Object before,
            Object after
    ) {
        repository.audit(
                auction.getTenantId(),
                auction.getOrganizationId(),
                actorUserId,
                auction.getId(),
                action,
                requestId,
                json(before),
                json(after)
        );
        String eventId = UUID.randomUUID().toString();
        outbox(
                eventId,
                auction.getId(),
                "audit.created",
                new AuditCreatedEvent(
                        eventId,
                        auction.getTenantId(),
                        actorUserId,
                        "cargo-auction-service",
                        action,
                        "AUCTION",
                        String.valueOf(auction.getId()),
                        requestId,
                        "SUCCESS"
                )
        );
        outbox(
                eventId + ":graph",
                auction.getId(),
                "graph.resource.changed",
                new GraphResourceChangedEvent(
                        eventId + ":graph", auction.getTenantId(), "AUCTION", auction.getId(),
                        auction.getOrganizationId(), null, auction.getStatus()
                )
        );
    }

    /** 在业务事务内写入可重试 Outbox 事件。 */
    private void outbox(long auctionId, String eventType, Object payload) {
        outbox(UUID.randomUUID().toString(), auctionId, eventType, payload);
    }

    /** 使用稳定事件 ID 写入 Outbox，保证竞价重试不产生重复事件。 */
    private void outbox(String eventId, long auctionId, String eventType, Object payload) {
        repository.outbox(eventId, auctionId, eventType, json(payload));
    }

    /** 将审计和 Outbox 载荷序列化为 JSON。 */
    private String json(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalStateException("拍卖事件序列化失败", exception);
        }
    }

    /** 生成便于运营查询的全局拍卖号。 */
    private String nextAuctionNo() {
        String day = DateTimeFormatter.BASIC_ISO_DATE
                .withZone(ZoneOffset.UTC)
                .format(Instant.now());
        return "A" + day + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    /** 生成全局出价号。 */
    private String nextBidNo() {
        String day = DateTimeFormatter.BASIC_ISO_DATE
                .withZone(ZoneOffset.UTC)
                .format(Instant.now());
        return "B" + day + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    /** 构造乐观锁或状态冲突异常。 */
    private BusinessException versionConflict() {
        return new BusinessException(
                "VERSION_CONFLICT",
                "拍卖状态或版本已变更",
                HttpStatus.CONFLICT
        );
    }

    /** 构造拍卖不存在异常，避免泄漏跨租户资源。 */
    private BusinessException notFound() {
        return new BusinessException("AUCTION_NOT_FOUND", "拍卖不存在", HttpStatus.NOT_FOUND);
    }

    /** 构造请求参数异常。 */
    private BusinessException badRequest(String code, String message) {
        return new BusinessException(code, message, HttpStatus.BAD_REQUEST);
    }

    private record BidEvent(
            String bidNo,
            long auctionId,
            long bidderUserId,
            BigDecimal amount,
            long version,
            Instant endAt,
            Instant acceptedAt
    ) { }

    private record BidAudit(String bidNo, BigDecimal amount, long version) { }
}
