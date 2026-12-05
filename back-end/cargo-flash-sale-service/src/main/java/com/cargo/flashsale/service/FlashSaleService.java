package com.cargo.flashsale.service;

import com.cargo.common.exception.BusinessException;
import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.common.security.AbacDataScopeCache;
import com.cargo.flashsale.client.OrganizationScopeClient;
import com.cargo.flashsale.client.PermissionClient;
import com.cargo.flashsale.dto.AbacFieldMask;
import com.cargo.flashsale.config.FlashSaleInfrastructureConfig;
import com.cargo.flashsale.config.FlashSaleProperties;
import com.cargo.flashsale.dto.AbacDataScope;
import com.cargo.flashsale.dto.CreateFlashSaleCampaignRequest;
import com.cargo.flashsale.dto.FlashSaleCampaignResponse;
import com.cargo.flashsale.dto.FlashSaleOrderEvent;
import com.cargo.flashsale.dto.FlashSaleOrderPageResponse;
import com.cargo.flashsale.dto.FlashSaleOrderResponse;
import com.cargo.flashsale.dto.OrganizationAbacContext;
import com.cargo.flashsale.dto.UpdateFlashSaleCampaignRequest;
import com.cargo.flashsale.dto.VersionRequest;
import com.cargo.flashsale.entity.FlashSaleCampaign;
import com.cargo.flashsale.repository.FlashSaleRepository;
import com.cargo.flashsale.token.BackOfficeTokenVerifier.CurrentUser;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 新车秒杀核心业务服务
 *
 * 管理接口的 RBAC 由 Controller 注解切面完成，本类继续校验继承自新车实体的
 * ABAC 数据范围。消费者抢购使用本地缓存、Redis、Lua 与 RabbitMQ，实现库存
 * 原子预占、一人一单、削峰入库和失败补偿。
 */
@Service
public class FlashSaleService implements FlashSaleApplicationService {
    private final FlashSaleRepository repository;
    private final StringRedisTemplate redisTemplate;
    private final RabbitTemplate rabbitTemplate;
    private final CampaignLocalCache localCache;
    private final FlashSaleProperties properties;
    private final PermissionClient permissionClient;
    private final OrganizationScopeClient organizationScopeClient;
    private final AbacDataScopeCache scopeCache;
    private final FlashSaleAbacDataScopeResolver scopeResolver;
    private final DefaultRedisScript<List> reserveScript;
    private final DefaultRedisScript<Long> rollbackScript;
    private final Map<Long, Object> loadLocks = new ConcurrentHashMap<>();

    /**
     * 创建秒杀核心服务并加载库存预占与回滚 Lua 脚本
     */
    public FlashSaleService(
            FlashSaleRepository repository,
            StringRedisTemplate redisTemplate,
            RabbitTemplate rabbitTemplate,
            CampaignLocalCache localCache,
            FlashSaleProperties properties,
            PermissionClient permissionClient,
            OrganizationScopeClient organizationScopeClient,
            AbacDataScopeCache scopeCache,
            FlashSaleAbacDataScopeResolver scopeResolver
    ) {
        this.repository = repository;
        this.redisTemplate = redisTemplate;
        this.rabbitTemplate = rabbitTemplate;
        this.localCache = localCache;
        this.properties = properties;
        this.permissionClient = permissionClient;
        this.organizationScopeClient = organizationScopeClient;
        this.scopeCache = scopeCache;
        this.scopeResolver = scopeResolver;

        this.reserveScript = new DefaultRedisScript<>();
        this.reserveScript.setLocation(new ClassPathResource("lua/reserve_flash_sale.lua"));
        this.reserveScript.setResultType(List.class);

        this.rollbackScript = new DefaultRedisScript<>();
        this.rollbackScript.setLocation(new ClassPathResource("lua/rollback_flash_sale.lua"));
        this.rollbackScript.setResultType(Long.class);
    }

    /**
     * 创建属于当前租户和可见新车组织的秒杀活动草稿
     */
    @Transactional
    public FlashSaleCampaignResponse create(
            CurrentUser user,
            CreateFlashSaleCampaignRequest request
    ) {
        if (user.tenantId() != request.tenantId()) {
            throw notFound();
        }
        requireInheritedVehicleScope(user, request.organizationId());
        requireValidWindow(request.startAt(), request.endAt());

        FlashSaleCampaign campaign = new FlashSaleCampaign();
        campaign.setTenantId(request.tenantId());
        campaign.setOrganizationId(request.organizationId());
        campaign.setVehicleId(request.vehicleId());
        campaign.setTitle(request.title().trim());
        campaign.setFixedPrice(request.fixedPrice());
        campaign.setTotalStock(request.totalStock());
        campaign.setStartAt(request.startAt());
        campaign.setEndAt(request.endAt());
        campaign.setStatus("DRAFT");
        campaign.setCreatedBy(user.userId());
        repository.createCampaign(campaign);
        return response(campaign, request.totalStock());
    }

    /**
     * 读取后台 ABAC 组织范围内的活动草稿和已发布活动
     */
    public List<FlashSaleCampaignResponse> listManaged(CurrentUser user, long organizationId) {
        AbacDataScope scope = requireInheritedVehicleScope(user, organizationId);
        return repository.listManaged(user.tenantId(), scope.organizationIds(), 100, 0)
                .stream()
                .map(campaign -> managedResponse(user, campaign, remainingStock(campaign)))
                .toList();
    }

    /**
     * 读取后台可管理的单个活动详情
     */
    public FlashSaleCampaignResponse detailManaged(CurrentUser user, long id) {
        FlashSaleCampaign campaign = managed(user, id);
        requireInheritedVehicleScope(user, campaign.getOrganizationId());
        return managedResponse(user, campaign, remainingStock(campaign));
    }

    /**
     * 修改未发布且未产生订单的活动草稿
     */
    @Transactional
    public FlashSaleCampaignResponse update(
            CurrentUser user,
            long id,
            UpdateFlashSaleCampaignRequest request
    ) {
        FlashSaleCampaign campaign = managed(user, id);
        requireInheritedVehicleScope(user, campaign.getOrganizationId());
        requireValidWindow(request.startAt(), request.endAt());

        campaign.setTitle(request.title().trim());
        campaign.setFixedPrice(request.fixedPrice());
        campaign.setTotalStock(request.totalStock());
        campaign.setStartAt(request.startAt());
        campaign.setEndAt(request.endAt());
        campaign.setVersion(request.version());
        if (repository.updateDraft(campaign) != 1) {
            throw versionConflict();
        }

        FlashSaleCampaign updated = managed(user, id);
        return managedResponse(user, updated, remainingStock(updated));
    }

    /**
     * 发布活动并预热消费者抢购路径的 Redis 与本地缓存
     */
    @Transactional
    public FlashSaleCampaignResponse publish(CurrentUser user, long id, VersionRequest request) {
        FlashSaleCampaign campaign = managed(user, id);
        requireInheritedVehicleScope(user, campaign.getOrganizationId());
        if (repository.publish(id, user.tenantId(), request.version()) != 1) {
            throw versionConflict();
        }

        FlashSaleCampaign published = managed(user, id);
        warm(published);
        return managedResponse(user, published, remainingStock(published));
    }

    /**
     * 下架未产生订单的活动并清除两级缓存
     */
    @Transactional
    public FlashSaleCampaignResponse unpublish(CurrentUser user, long id, VersionRequest request) {
        FlashSaleCampaign campaign = managed(user, id);
        requireInheritedVehicleScope(user, campaign.getOrganizationId());
        if (repository.unpublish(id, user.tenantId(), request.version()) != 1) {
            throw versionConflict();
        }

        invalidateCampaignCache(id);
        FlashSaleCampaign draft = managed(user, id);
        return managedResponse(user, draft, remainingStock(draft));
    }

    /**
     * 删除未发布且未产生订单的活动草稿
     */
    @Transactional
    public void delete(CurrentUser user, long id) {
        FlashSaleCampaign campaign = managed(user, id);
        requireInheritedVehicleScope(user, campaign.getOrganizationId());
        if (repository.deleteDraft(id, user.tenantId()) != 1) {
            throw versionConflict();
        }
        invalidateCampaignCache(id);
    }

    /**
     * 分页读取后台有权访问的秒杀订单流水
     */
    public FlashSaleOrderPageResponse listOrders(
            CurrentUser user,
            long id,
            int page,
            int pageSize
    ) {
        FlashSaleCampaign campaign = managed(user, id);
        requireInheritedVehicleScope(user, campaign.getOrganizationId());
        int normalizedPage = Math.max(1, page);
        int normalizedPageSize = Math.min(Math.max(1, pageSize), 100);
        int offset = (normalizedPage - 1) * normalizedPageSize;
        List<AbacFieldMask> masks = resolveFieldMasks(user, "flash_sale_order");
        List<com.cargo.flashsale.dto.FlashSaleOrderRecordResponse> items = repository
                .listOrders(id, normalizedPageSize, offset)
                .stream()
                .map(item -> FlashSaleAbacResponseMapper.order(item, masks))
                .toList();
        return new FlashSaleOrderPageResponse(
                items,
                repository.countOrders(id),
                normalizedPage,
                normalizedPageSize
        );
    }

    /**
     * 通过两级缓存读取门户已发布活动及近实时剩余库存
     */
    public FlashSaleCampaignResponse get(long id) {
        FlashSaleCampaign campaign = repository.findCampaign(id).orElseThrow(this::notFound);
        if (!"PUBLISHED".equals(campaign.getStatus())) {
            throw notFound();
        }
        Map<String, String> cached = loadCampaign(id);
        int stock = Integer.parseInt(cached.get("stock"));
        return response(campaign, stock);
    }

    /**
     * 查询当前门户可展示的全部秒杀活动
     */
    public List<FlashSaleCampaignResponse> list() {
        return repository.findActiveCampaigns()
                .stream()
                .map(campaign -> get(campaign.getId()))
                .toList();
    }

    /**
     * 使用 Redis Lua 原子预占库存和购买资格，成功后发送订单事件
     */
    public FlashSaleOrderResponse reserve(
            long campaignId,
            long customerUserId,
            String idempotencyKey
    ) {
        Map<String, String> campaign = loadCampaign(campaignId);
        String orderNo = nextOrderNo();
        long ttl = reservationTtl(campaign);
        String idempotencyRedisKey = idempotencyRedisKey(
                campaignId,
                customerUserId,
                idempotencyKey
        );

        List<?> result = redisTemplate.execute(
                reserveScript,
                List.of(campaignKey(campaignId), buyersKey(campaignId), idempotencyRedisKey),
                String.valueOf(Instant.now().toEpochMilli()),
                String.valueOf(customerUserId),
                orderNo,
                String.valueOf(ttl)
        );
        if (result == null || result.size() < 2) {
            throw unavailable();
        }

        String code = String.valueOf(result.get(0));
        String resolvedOrderNo = String.valueOf(result.get(1));
        if ("DUPLICATE_REQUEST".equals(code)) {
            return new FlashSaleOrderResponse(resolvedOrderNo, campaignId, "ACCEPTED");
        }
        if (!"ACCEPTED".equals(code)) {
            throw saleError(code);
        }

        publishOrderEvent(
                campaignId,
                customerUserId,
                orderNo,
                campaign,
                idempotencyRedisKey
        );
        localCache.invalidate(campaignId);
        return new FlashSaleOrderResponse(orderNo, campaignId, "ACCEPTED");
    }

    /**
     * 消费预占成功事件并使用唯一键与条件更新幂等落库
     */
    @RabbitListener(queues = FlashSaleInfrastructureConfig.ORDER_QUEUE)
    @Transactional
    public void persistOrder(FlashSaleOrderEvent event) {
        if (repository.insertOrder(event) == 0) {
            return;
        }
        if (repository.increaseSoldStock(event.campaignId()) != 1) {
            throw new IllegalStateException("秒杀数据库库存与 Redis 预占结果不一致");
        }
    }

    /**
     * 发送订单事件；队列不可用时通过 Lua 恢复库存、购买资格和幂等键
     */
    private void publishOrderEvent(
            long campaignId,
            long customerUserId,
            String orderNo,
            Map<String, String> campaign,
            String idempotencyRedisKey
    ) {
        FlashSaleOrderEvent event = new FlashSaleOrderEvent(
                orderNo,
                campaignId,
                customerUserId,
                new BigDecimal(campaign.get("fixedPrice"))
        );
        try {
            rabbitTemplate.convertAndSend(
                    FlashSaleInfrastructureConfig.ORDER_EXCHANGE,
                    FlashSaleInfrastructureConfig.ORDER_ROUTING_KEY,
                    event
            );
        } catch (AmqpException exception) {
            redisTemplate.execute(
                    rollbackScript,
                    List.of(campaignKey(campaignId), buyersKey(campaignId), idempotencyRedisKey),
                    String.valueOf(customerUserId)
            );
            throw new BusinessException(
                    "ORDER_QUEUE_UNAVAILABLE",
                    "订单队列暂时不可用，请重试",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    /**
     * 本地缓存未命中时读取 Redis，Redis 未命中时按活动粒度互斥回源数据库
     */
    private Map<String, String> loadCampaign(long id) {
        Map<String, String> local = localCache.get(id);
        if (local != null) {
            return local;
        }

        Map<Object, Object> redis = redisTemplate.opsForHash().entries(campaignKey(id));
        if (!redis.isEmpty()) {
            Map<String, String> value = stringMap(redis);
            localCache.put(id, value);
            return value;
        }

        Object lock = loadLocks.computeIfAbsent(id, ignored -> new Object());
        synchronized (lock) {
            try {
                redis = redisTemplate.opsForHash().entries(campaignKey(id));
                if (redis.isEmpty()) {
                    warm(repository.findCampaign(id).orElseThrow(this::notFound));
                }
                Map<String, String> value = stringMap(
                        redisTemplate.opsForHash().entries(campaignKey(id))
                );
                localCache.put(id, value);
                return value;
            } finally {
                loadLocks.remove(id);
            }
        }
    }

    /**
     * 将数据库活动投影到 Redis，并按活动结束时间控制缓存生命周期
     */
    private void warm(FlashSaleCampaign campaign) {
        Map<String, String> value = Map.of(
                "status", "PUBLISHED".equals(campaign.getStatus())
                        ? "ACTIVE"
                        : campaign.getStatus(),
                "startAt", String.valueOf(campaign.getStartAt().toEpochMilli()),
                "endAt", String.valueOf(campaign.getEndAt().toEpochMilli()),
                "stock", String.valueOf(remainingStock(campaign)),
                "fixedPrice", campaign.getFixedPrice().toPlainString()
        );
        String key = campaignKey(campaign.getId());
        redisTemplate.opsForHash().putAll(key, value);

        long ttl = Math.max(
                properties.redisCacheSeconds(),
                Duration.between(Instant.now(), campaign.getEndAt()).plusDays(1).toSeconds()
        );
        redisTemplate.expire(key, Duration.ofSeconds(ttl));
        localCache.put(campaign.getId(), value);
    }

    /**
     * 校验当前用户对活动所属新车组织的继承 ABAC 数据范围
     */
    private AbacDataScope requireInheritedVehicleScope(
            CurrentUser user,
            long targetOrganizationId
    ) {
        AbacDataScope scope = scopeResolver.resolve(user);
        if (!scope.organizationIds().contains(targetOrganizationId)) {
            throw new BusinessException(
                    "POLICY_DENIED",
                    "当前用户没有访问关联新车车源数据的权限",
                    HttpStatus.FORBIDDEN
            );
        }
        return scope;
    }

    /**
     * 读取当前租户可管理的活动，跨租户时统一按不存在处理
     */
    private FlashSaleCampaign managed(CurrentUser user, long id) {
        FlashSaleCampaign campaign = repository.findCampaign(id).orElseThrow(this::notFound);
        if (campaign.getTenantId() != user.tenantId()) {
            throw notFound();
        }
        return campaign;
    }

    /**
     * 将活动实体转换为接口响应
     */
    private FlashSaleCampaignResponse response(FlashSaleCampaign campaign, int stock) {
        return new FlashSaleCampaignResponse(
                campaign.getId(),
                campaign.getVehicleId(),
                campaign.getTitle(),
                campaign.getFixedPrice(),
                campaign.getTotalStock(),
                stock,
                campaign.getStartAt(),
                campaign.getEndAt(),
                campaign.getStatus(),
                campaign.getVersion()
        );
    }

    /** 将当前租户权限包的列级遮蔽规则应用到后台活动响应。 */
    private FlashSaleCampaignResponse managedResponse(
            CurrentUser user,
            FlashSaleCampaign campaign,
            int stock
    ) {
        FlashSaleCampaignResponse value = response(campaign, stock);
        if (RbacAuthorizationContext.isPlatformSuperAdmin()) {
            return value;
        }
        return FlashSaleAbacResponseMapper.campaign(
                value,
                resolveFieldMasks(user, "flash_sale")
        );
    }

    /** 从权限中心获取当前用户在指定秒杀实体上的列级脱敏指令。 */
    private List<AbacFieldMask> resolveFieldMasks(CurrentUser user, String resourceType) {
        String cacheKey = "flash-sale:" + user.tenantId() + ":" + user.userId()
                + ":" + resourceType + ":masks";
        return scopeCache.getOrResolve(
                cacheKey,
                () -> permissionClient.resolveFieldMasks(
                        user,
                        organizationScopeClient.getAbacContext(
                                user.tenantId(), user.userId()),
                        resourceType
                )
        );
    }

    /**
     * 转换 Redis Hash 的对象键值为不可变字符串 Map
     */
    private Map<String, String> stringMap(Map<Object, Object> value) {
        return value.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                entry -> String.valueOf(entry.getKey()),
                entry -> String.valueOf(entry.getValue())
        ));
    }

    /**
     * 校验活动结束时间严格晚于开始时间
     */
    private void requireValidWindow(Instant startAt, Instant endAt) {
        if (!endAt.isAfter(startAt)) {
            throw invalid("INVALID_SALE_WINDOW", "结束时间必须晚于开始时间");
        }
    }

    /**
     * 清除活动的本地与 Redis 缓存
     */
    private void invalidateCampaignCache(long id) {
        localCache.invalidate(id);
        redisTemplate.delete(campaignKey(id));
    }

    /**
     * 计算数据库活动的剩余库存
     */
    private int remainingStock(FlashSaleCampaign campaign) {
        return campaign.getTotalStock() - campaign.getSoldStock();
    }

    /**
     * 生成秒杀订单号
     */
    private String nextOrderNo() {
        return "FS" + Instant.now().toEpochMilli()
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /**
     * 计算预占结果和幂等键的 Redis 生命周期
     */
    private long reservationTtl(Map<String, String> campaign) {
        Instant endAt = Instant.ofEpochMilli(Long.parseLong(campaign.get("endAt")));
        return Math.max(
                3600,
                Duration.between(Instant.now(), endAt).plusDays(1).toSeconds()
        );
    }

    /**
     * 返回活动 Redis Hash 键
     */
    private String campaignKey(long id) {
        return "cargo:flash-sale:campaign:" + id;
    }

    /**
     * 返回活动已购买用户集合键
     */
    private String buyersKey(long id) {
        return "cargo:flash-sale:buyers:" + id;
    }

    /**
     * 返回消费者请求幂等键
     */
    private String idempotencyRedisKey(long campaignId, long customerId, String key) {
        return "cargo:flash-sale:idempotency:" + campaignId + ":" + customerId + ":" + key;
    }

    /**
     * 将 Lua 拒绝编码转换为稳定业务异常
     */
    private BusinessException saleError(String code) {
        return switch (code) {
            case "SOLD_OUT" -> invalid(code, "商品已售罄");
            case "ONE_ORDER_PER_CUSTOMER" -> invalid(code, "每位用户限购一单");
            case "OUTSIDE_SALE_WINDOW" -> invalid(code, "当前不在秒杀时间内");
            case "CAMPAIGN_NOT_ACTIVE" -> invalid(code, "秒杀活动未启用");
            default -> unavailable();
        };
    }

    /**
     * 返回活动状态或版本冲突异常
     */
    private BusinessException versionConflict() {
        return invalid("VERSION_CONFLICT", "秒杀活动状态或版本已变更");
    }

    /**
     * 返回参数或活动状态冲突异常
     */
    private BusinessException invalid(String code, String message) {
        return new BusinessException(code, message, HttpStatus.CONFLICT);
    }

    /**
     * 返回不泄露租户归属的活动不存在异常
     */
    private BusinessException notFound() {
        return new BusinessException(
                "FLASH_SALE_NOT_FOUND",
                "秒杀活动不存在",
                HttpStatus.NOT_FOUND
        );
    }

    /**
     * 返回统一的秒杀基础设施不可用异常
     */
    private BusinessException unavailable() {
        return new BusinessException(
                "FLASH_SALE_UNAVAILABLE",
                "秒杀服务暂时不可用",
                HttpStatus.SERVICE_UNAVAILABLE
        );
    }
}
