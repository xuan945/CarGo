package com.cargo.flashsale.service;

import com.cargo.flashsale.dto.CreateFlashSaleCampaignRequest;
import com.cargo.flashsale.dto.FlashSaleCampaignResponse;
import com.cargo.flashsale.dto.FlashSaleOrderEvent;
import com.cargo.flashsale.dto.FlashSaleOrderPageResponse;
import com.cargo.flashsale.dto.FlashSaleOrderResponse;
import com.cargo.flashsale.dto.UpdateFlashSaleCampaignRequest;
import com.cargo.flashsale.dto.VersionRequest;
import com.cargo.flashsale.token.BackOfficeTokenVerifier.CurrentUser;
import java.util.List;

/**
 * 新车秒杀应用服务接口。
 *
 * HTTP 与消息入口只依赖本接口；库存缓存、Lua、消息投递和 ABAC 数据范围由实现类封装。
 */
public interface FlashSaleApplicationService {
    FlashSaleCampaignResponse create(CurrentUser user, CreateFlashSaleCampaignRequest request);
    List<FlashSaleCampaignResponse> listManaged(CurrentUser user, long organizationId);
    FlashSaleCampaignResponse detailManaged(CurrentUser user, long id);
    FlashSaleCampaignResponse update(CurrentUser user, long id, UpdateFlashSaleCampaignRequest request);
    FlashSaleCampaignResponse publish(CurrentUser user, long id, VersionRequest request);
    FlashSaleCampaignResponse unpublish(CurrentUser user, long id, VersionRequest request);
    void delete(CurrentUser user, long id);
    FlashSaleOrderPageResponse listOrders(CurrentUser user, long id, int page, int pageSize);
    FlashSaleCampaignResponse get(long id);
    List<FlashSaleCampaignResponse> list();
    FlashSaleOrderResponse reserve(long campaignId, long customerUserId, String idempotencyKey);
    void persistOrder(FlashSaleOrderEvent event);
}
