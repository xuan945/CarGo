package com.cargo.flashsale.service;

import com.cargo.common.exception.BusinessException;
import com.cargo.flashsale.config.FlashSaleInfrastructureConfig;
import com.cargo.flashsale.config.FlashSaleProperties;
import com.cargo.flashsale.client.PermissionClient;
import com.cargo.flashsale.client.OrganizationScopeClient;
import com.cargo.flashsale.dto.AbacDataScope;
import com.cargo.flashsale.dto.OrganizationAbacContext;
import com.cargo.flashsale.dto.CreateFlashSaleCampaignRequest;
import com.cargo.flashsale.dto.FlashSaleCampaignResponse;
import com.cargo.flashsale.dto.FlashSaleOrderEvent;
import com.cargo.flashsale.dto.FlashSaleOrderResponse;
import com.cargo.flashsale.dto.FlashSaleOrderPageResponse;
import com.cargo.flashsale.dto.UpdateFlashSaleCampaignRequest;
import com.cargo.flashsale.dto.VersionRequest;
import com.cargo.flashsale.token.BackOfficeTokenVerifier.CurrentUser;
import com.cargo.flashsale.entity.FlashSaleCampaign;
import com.cargo.flashsale.repository.FlashSaleRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.AmqpException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 新车秒杀核心服务
 *
 * 查询使用 Caffeine 与 Redis 两级缓存，库存和一人一单由 Redis Lua 原子裁决，
 * 订单通过 RabbitMQ 削峰后幂等落库，数据库唯一键作为最终一致性防线
 */
@Service
public class FlashSaleService {
    private final FlashSaleRepository repository; private final StringRedisTemplate redisTemplate;
    private final RabbitTemplate rabbitTemplate; private final CampaignLocalCache localCache;
    private final FlashSaleProperties properties; private final DefaultRedisScript<List> reserveScript;
    private final PermissionClient permissionClient;
    private final OrganizationScopeClient organizationScopeClient;
    private final DefaultRedisScript<Long> rollbackScript;
    private final Map<Long,Object> loadLocks=new ConcurrentHashMap<>();

    /** 创建秒杀核心服务并加载 Lua 脚本 */
    public FlashSaleService(FlashSaleRepository repository,StringRedisTemplate redisTemplate,RabbitTemplate rabbitTemplate,
                            CampaignLocalCache localCache,FlashSaleProperties properties,PermissionClient permissionClient,OrganizationScopeClient organizationScopeClient){this.repository=repository;this.redisTemplate=redisTemplate;this.rabbitTemplate=rabbitTemplate;this.localCache=localCache;this.properties=properties;this.permissionClient=permissionClient;this.organizationScopeClient=organizationScopeClient;this.reserveScript=new DefaultRedisScript<>();this.reserveScript.setLocation(new ClassPathResource("lua/reserve_flash_sale.lua"));this.reserveScript.setResultType(List.class);this.rollbackScript=new DefaultRedisScript<>();this.rollbackScript.setLocation(new ClassPathResource("lua/rollback_flash_sale.lua"));this.rollbackScript.setResultType(Long.class);}

    /** 由受信管理端创建活动并预热本地与 Redis 活动库存 */
    @Transactional
    public FlashSaleCampaignResponse create(CurrentUser user,CreateFlashSaleCampaignRequest request){if(user.tenantId()!=request.tenantId())throw notFound();requireInheritedVehicleScope(user,"flash_sale:create",request.organizationId());if(!request.endAt().isAfter(request.startAt()))throw invalid("INVALID_SALE_WINDOW","结束时间必须晚于开始时间");FlashSaleCampaign campaign=new FlashSaleCampaign();campaign.setTenantId(request.tenantId());campaign.setOrganizationId(request.organizationId());campaign.setVehicleId(request.vehicleId());campaign.setTitle(request.title().trim());campaign.setFixedPrice(request.fixedPrice());campaign.setTotalStock(request.totalStock());campaign.setStartAt(request.startAt());campaign.setEndAt(request.endAt());campaign.setStatus("DRAFT");campaign.setCreatedBy(user.userId());repository.createCampaign(campaign);return response(campaign,request.totalStock());}

    /** 读取后台组织范围内的活动草稿和已发布活动。 */
    public List<FlashSaleCampaignResponse> listManaged(CurrentUser user,long organizationId){AbacDataScope scope=requireInheritedVehicleScope(user,"flash_sale:read",organizationId);return repository.listManaged(user.tenantId(),scope.organizationIds(),100,0).stream().map(c->response(c,c.getTotalStock()-c.getSoldStock())).toList();}
    /** 后台读取单个活动详情，允许查看草稿及完整管理字段。 */
    public FlashSaleCampaignResponse detailManaged(CurrentUser user,long id){FlashSaleCampaign campaign=managed(user,id);requireInheritedVehicleScope(user,"flash_sale:read",campaign.getOrganizationId());return response(campaign,campaign.getTotalStock()-campaign.getSoldStock());}
    /** 修改未发布且未有订单的活动草稿。 */
    @Transactional public FlashSaleCampaignResponse update(CurrentUser user,long id,UpdateFlashSaleCampaignRequest request){FlashSaleCampaign campaign=managed(user,id);requireInheritedVehicleScope(user,"flash_sale:update",campaign.getOrganizationId());if(!request.endAt().isAfter(request.startAt()))throw invalid("INVALID_SALE_WINDOW","结束时间必须晚于开始时间");campaign.setTitle(request.title().trim());campaign.setFixedPrice(request.fixedPrice());campaign.setTotalStock(request.totalStock());campaign.setStartAt(request.startAt());campaign.setEndAt(request.endAt());campaign.setVersion(request.version());if(repository.updateDraft(campaign)!=1)throw invalid("VERSION_CONFLICT","秒杀活动状态或版本已变更");return response(managed(user,id),campaign.getTotalStock()-campaign.getSoldStock());}
    /** 发布活动并预热抢购路径的多级缓存。 */
    @Transactional public FlashSaleCampaignResponse publish(CurrentUser user,long id,VersionRequest request){FlashSaleCampaign campaign=managed(user,id);requireInheritedVehicleScope(user,"flash_sale:publish",campaign.getOrganizationId());if(repository.publish(id,user.tenantId(),request.version())!=1)throw invalid("VERSION_CONFLICT","秒杀活动状态或版本已变更");FlashSaleCampaign published=managed(user,id);warm(published);return response(published,published.getTotalStock()-published.getSoldStock());}
    /** 下架尚未产生订单的已发布活动。 */
    @Transactional public FlashSaleCampaignResponse unpublish(CurrentUser user,long id,VersionRequest request){FlashSaleCampaign campaign=managed(user,id);requireInheritedVehicleScope(user,"flash_sale:unpublish",campaign.getOrganizationId());if(repository.unpublish(id,user.tenantId(),request.version())!=1)throw invalid("VERSION_CONFLICT","秒杀活动状态或版本已变更");localCache.invalidate(id);redisTemplate.delete(campaignKey(id));FlashSaleCampaign draft=managed(user,id);return response(draft,draft.getTotalStock()-draft.getSoldStock());}
    /** 删除未发布且未产生订单的活动草稿。 */
    @Transactional public void delete(CurrentUser user,long id){FlashSaleCampaign campaign=managed(user,id);requireInheritedVehicleScope(user,"flash_sale:delete",campaign.getOrganizationId());if(repository.deleteDraft(id,user.tenantId())!=1)throw invalid("VERSION_CONFLICT","仅可删除无订单的活动草稿");localCache.invalidate(id);redisTemplate.delete(campaignKey(id));}
    /** 读取某活动订单流水，仅限拥有订单读取权限的后台用户。 */
    public FlashSaleOrderPageResponse listOrders(CurrentUser user,long id,int page,int pageSize){FlashSaleCampaign campaign=managed(user,id);requireInheritedVehicleScope(user,"flash_sale_order:read",campaign.getOrganizationId());int p=Math.max(1,page);int size=Math.min(Math.max(1,pageSize),100);return new FlashSaleOrderPageResponse(repository.listOrders(id,size,(p-1)*size),repository.countOrders(id),p,size);}

    /** 通过多级缓存读取秒杀活动与近实时剩余库存 */
    public FlashSaleCampaignResponse get(long id){FlashSaleCampaign campaign=repository.findCampaign(id).orElseThrow(this::notFound);if(!"PUBLISHED".equals(campaign.getStatus()))throw notFound();Map<String,String> cached=loadCampaign(id);int stock=Integer.parseInt(cached.get("stock"));return response(campaign,stock);}

    /** 查询当前可展示的秒杀活动 */
    public List<FlashSaleCampaignResponse> list(){return repository.findActiveCampaigns().stream().map(campaign->get(campaign.getId())).toList();}

    /** 原子预占库存和购买资格，成功后向可靠队列发送订单事件 */
    public FlashSaleOrderResponse reserve(long campaignId,long customerUserId,String idempotencyKey){Map<String,String> campaign=loadCampaign(campaignId);String orderNo="FS"+Instant.now().toEpochMilli()+UUID.randomUUID().toString().substring(0,8).toUpperCase();long ttl=Math.max(3600,Duration.between(Instant.now(),Instant.ofEpochMilli(Long.parseLong(campaign.get("endAt")))).plusDays(1).toSeconds());String idempotencyRedisKey=idempotencyRedisKey(campaignId,customerUserId,idempotencyKey);List<?> result=redisTemplate.execute(reserveScript,List.of(campaignKey(campaignId),buyersKey(campaignId),idempotencyRedisKey),String.valueOf(Instant.now().toEpochMilli()),String.valueOf(customerUserId),orderNo,String.valueOf(ttl));if(result==null||result.size()<2)throw new BusinessException("FLASH_SALE_UNAVAILABLE","秒杀服务暂时不可用",HttpStatus.SERVICE_UNAVAILABLE);String code=String.valueOf(result.get(0));String resolvedOrderNo=String.valueOf(result.get(1));if("DUPLICATE_REQUEST".equals(code))return new FlashSaleOrderResponse(resolvedOrderNo,campaignId,"ACCEPTED");if(!"ACCEPTED".equals(code))throw saleError(code);try{rabbitTemplate.convertAndSend(FlashSaleInfrastructureConfig.ORDER_EXCHANGE,FlashSaleInfrastructureConfig.ORDER_ROUTING_KEY,new FlashSaleOrderEvent(orderNo,campaignId,customerUserId,new java.math.BigDecimal(campaign.get("fixedPrice"))));}catch(AmqpException exception){redisTemplate.execute(rollbackScript,List.of(campaignKey(campaignId),buyersKey(campaignId),idempotencyRedisKey),String.valueOf(customerUserId));throw new BusinessException("ORDER_QUEUE_UNAVAILABLE","订单队列暂时不可用，请重试",HttpStatus.SERVICE_UNAVAILABLE);}localCache.invalidate(campaignId);return new FlashSaleOrderResponse(orderNo,campaignId,"ACCEPTED");}

    /** 消费预占成功消息，使用订单唯一键与条件库存更新实现幂等落库 */
    @RabbitListener(queues=FlashSaleInfrastructureConfig.ORDER_QUEUE)
    @Transactional
    public void persistOrder(FlashSaleOrderEvent event){if(repository.insertOrder(event)==0)return;if(repository.increaseSoldStock(event.campaignId())!=1)throw new IllegalStateException("秒杀数据库库存与 Redis 预占结果不一致");}

    /** 本地缓存未命中时读取 Redis；Redis 未命中时按活动粒度互斥回源数据库 */
    private Map<String,String> loadCampaign(long id){Map<String,String> local=localCache.get(id);if(local!=null)return local;Map<Object,Object> redis=redisTemplate.opsForHash().entries(campaignKey(id));if(!redis.isEmpty()){Map<String,String> value=redis.entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(entry->String.valueOf(entry.getKey()),entry->String.valueOf(entry.getValue())));localCache.put(id,value);return value;}Object lock=loadLocks.computeIfAbsent(id,key->new Object());synchronized(lock){try{redis=redisTemplate.opsForHash().entries(campaignKey(id));if(redis.isEmpty())warm(repository.findCampaign(id).orElseThrow(this::notFound));Map<Object,Object> loaded=redisTemplate.opsForHash().entries(campaignKey(id));Map<String,String> value=loaded.entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(entry->String.valueOf(entry.getKey()),entry->String.valueOf(entry.getValue())));localCache.put(id,value);return value;}finally{loadLocks.remove(id);}}}

    /** 将数据库活动投影到 Redis，并使用活动结束时间控制缓存生命周期 */
    private void warm(FlashSaleCampaign campaign){Map<String,String> value=Map.of("status","PUBLISHED".equals(campaign.getStatus())?"ACTIVE":campaign.getStatus(),"startAt",String.valueOf(campaign.getStartAt().toEpochMilli()),"endAt",String.valueOf(campaign.getEndAt().toEpochMilli()),"stock",String.valueOf(campaign.getTotalStock()-campaign.getSoldStock()),"fixedPrice",campaign.getFixedPrice().toPlainString());String key=campaignKey(campaign.getId());redisTemplate.opsForHash().putAll(key,value);long ttl=Math.max(properties.redisCacheSeconds(),Duration.between(Instant.now(),campaign.getEndAt()).plusDays(1).toSeconds());redisTemplate.expire(key,Duration.ofSeconds(ttl));localCache.put(campaign.getId(),value);}
    private FlashSaleCampaignResponse response(FlashSaleCampaign campaign,int stock){return new FlashSaleCampaignResponse(campaign.getId(),campaign.getVehicleId(),campaign.getTitle(),campaign.getFixedPrice(),campaign.getTotalStock(),stock,campaign.getStartAt(),campaign.getEndAt(),campaign.getStatus(),campaign.getVersion());}
    private String campaignKey(long id){return "cargo:flash-sale:campaign:"+id;} private String buyersKey(long id){return "cargo:flash-sale:buyers:"+id;} private String idempotencyRedisKey(long campaignId,long customerId,String key){return "cargo:flash-sale:idempotency:"+campaignId+":"+customerId+":"+key;}
    private BusinessException saleError(String code){return switch(code){case "SOLD_OUT"->invalid(code,"商品已售罄");case "ONE_ORDER_PER_CUSTOMER"->invalid(code,"每位用户限购一单");case "OUTSIDE_SALE_WINDOW"->invalid(code,"当前不在秒杀时间内");case "CAMPAIGN_NOT_ACTIVE"->invalid(code,"秒杀活动未启用");default->new BusinessException("FLASH_SALE_UNAVAILABLE","秒杀服务暂时不可用",HttpStatus.SERVICE_UNAVAILABLE);};}
    private BusinessException invalid(String code,String message){return new BusinessException(code,message,HttpStatus.CONFLICT);} private BusinessException notFound(){return new BusinessException("FLASH_SALE_NOT_FOUND","秒杀活动不存在",HttpStatus.NOT_FOUND);}
    private FlashSaleCampaign managed(CurrentUser user,long id){FlashSaleCampaign campaign=repository.findCampaign(id).orElseThrow(this::notFound);if(campaign.getTenantId()!=user.tenantId())throw notFound();return campaign;}
    private AbacDataScope requireInheritedVehicleScope(CurrentUser user,String action,long targetOrganizationId){OrganizationAbacContext context=organizationScopeClient.getAbacContext(user.tenantId(),user.userId());permissionClient.require(user,action,context.organizationId());AbacDataScope scope=permissionClient.resolveInheritedVehicleScope(user,context);if(!scope.organizationIds().contains(targetOrganizationId))throw new BusinessException("POLICY_DENIED","当前用户没有访问关联新车车源数据的权限",HttpStatus.FORBIDDEN);return scope;}
}
