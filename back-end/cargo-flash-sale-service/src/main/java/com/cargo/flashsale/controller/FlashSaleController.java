package com.cargo.flashsale.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.exception.BusinessException;
import com.cargo.common.security.RbacRequirePermission;
import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.common.security.JwtAuthenticationContext;
import com.cargo.flashsale.dto.CreateFlashSaleCampaignRequest;
import com.cargo.flashsale.dto.FlashSaleCampaignResponse;
import com.cargo.flashsale.dto.FlashSaleOrderPageResponse;
import com.cargo.flashsale.dto.FlashSaleOrderResponse;
import com.cargo.flashsale.dto.UpdateFlashSaleCampaignRequest;
import com.cargo.flashsale.dto.VersionRequest;
import com.cargo.flashsale.service.FlashSaleApplicationService;
import com.cargo.flashsale.token.BackOfficeTokenVerifier;
import com.cargo.flashsale.token.CustomerTokenVerifier;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 新车秒杀 HTTP 控制器
 *
 * 消费者仅可读取已发布活动和提交订单，活动及订单管理均使用后台 JWT 与权限中心校验
 *
 * 本类只处理 HTTP 身份边界、参数校验与统一响应，不处理库存原子扣减或权限决策
 */
@RestController
@RequestMapping("/api/v1/flash-sales")
public class FlashSaleController {
    private final FlashSaleApplicationService service;

    /** 创建秒杀 HTTP 控制器。 */
    public FlashSaleController(FlashSaleApplicationService service) {
        this.service = service;
    }

    /** 创建一个需要权限的秒杀活动草稿。 */
    @PostMapping
    @RbacRequirePermission("flash_sale:create")
    public ApiResponse<FlashSaleCampaignResponse> create(
            @RequestHeader("Authorization") String authorization,
            @Valid @RequestBody CreateFlashSaleCampaignRequest request,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        String id = resolve(requestId);
        return ApiResponse.success(service.create(currentUser(), request), id);
    }

    /** 修改秒杀草稿。 */
    @PatchMapping("/{campaignId}")
    @RbacRequirePermission("flash_sale:update")
    public ApiResponse<FlashSaleCampaignResponse> update(
            @RequestHeader("Authorization") String authorization,
            @PathVariable long campaignId,
            @Valid @RequestBody UpdateFlashSaleCampaignRequest request,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        String id = resolve(requestId);
        return ApiResponse.success(service.update(currentUser(), campaignId, request), id);
    }

    /** 直接发布秒杀活动，不经过审核流程。 */
    @PostMapping("/{campaignId}/publish")
    @RbacRequirePermission("flash_sale:publish")
    public ApiResponse<FlashSaleCampaignResponse> publish(
            @RequestHeader("Authorization") String authorization,
            @PathVariable long campaignId,
            @Valid @RequestBody VersionRequest request,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        String id = resolve(requestId);
        return ApiResponse.success(service.publish(currentUser(), campaignId, request), id);
    }

    /** 下架未产生订单的活动。 */
    @PostMapping("/{campaignId}/unpublish")
    @RbacRequirePermission("flash_sale:unpublish")
    public ApiResponse<FlashSaleCampaignResponse> unpublish(
            @RequestHeader("Authorization") String authorization,
            @PathVariable long campaignId,
            @Valid @RequestBody VersionRequest request,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        String id = resolve(requestId);
        return ApiResponse.success(service.unpublish(currentUser(), campaignId, request), id);
    }

    /** 删除未发布且没有订单的草稿。 */
    @DeleteMapping("/{campaignId}")
    @RbacRequirePermission("flash_sale:delete")
    public ApiResponse<Void> delete(
            @RequestHeader("Authorization") String authorization,
            @PathVariable long campaignId,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        String id = resolve(requestId);
        service.delete(currentUser(), campaignId);
        return ApiResponse.success(null, id);
    }

    /** 消费者读取已发布的秒杀活动。 */
    @GetMapping
    public ApiResponse<List<FlashSaleCampaignResponse>> list(@RequestHeader(value = "X-Request-Id", required = false) String requestId) {
        return ApiResponse.success(service.list(), resolve(requestId));
    }

    /** 消费者读取一个已发布秒杀活动。 */
    @GetMapping("/{campaignId}")
    public ApiResponse<FlashSaleCampaignResponse> get(
            @PathVariable long campaignId,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        return ApiResponse.success(service.get(campaignId), resolve(requestId));
    }

    /** 后台按组织权限读取活动管理列表。 */
    @GetMapping("/management")
    @RbacRequirePermission("flash_sale:read")
    public ApiResponse<List<FlashSaleCampaignResponse>> listManaged(
            @RequestHeader("Authorization") String authorization,
            @RequestParam long organizationId,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        return ApiResponse.success(service.listManaged(currentUser(), organizationId), resolve(requestId));
    }

    /** 后台读取单个秒杀活动详情。 */
    @GetMapping("/management/{campaignId}")
    @RbacRequirePermission("flash_sale:read")
    public ApiResponse<FlashSaleCampaignResponse> detailManaged(
            @RequestHeader("Authorization") String authorization,
            @PathVariable long campaignId,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        return ApiResponse.success(service.detailManaged(currentUser(), campaignId), resolve(requestId));
    }

    /** 后台按权限读取秒杀订单流水。 */
    @GetMapping("/{campaignId}/orders")
    @RbacRequirePermission("flash_sale_order:read")
    public ApiResponse<FlashSaleOrderPageResponse> listOrders(
            @RequestHeader("Authorization") String authorization,
            @PathVariable long campaignId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        return ApiResponse.success(service.listOrders(currentUser(), campaignId, page, pageSize), resolve(requestId));
    }

    /** 外部购买用户提交一人一单的秒杀请求。 */
    @PostMapping("/{campaignId}/orders")
    public ApiResponse<FlashSaleOrderResponse> reserve(
            @PathVariable long campaignId,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
            throw new BusinessException("INVALID_IDEMPOTENCY_KEY", "幂等键不能为空且不能超过 128 个字符", HttpStatus.BAD_REQUEST);
        }
        long customerId = JwtAuthenticationContext.requirePrincipal(
                CustomerTokenVerifier.CurrentCustomer.class
        ).userId();
        return ApiResponse.success(service.reserve(campaignId, customerId, idempotencyKey), resolve(requestId));
    }

    /** 生成或复用请求追踪 ID。 */
    private String resolve(String requestId) {
        return requestId == null || requestId.isBlank() ? UUID.randomUUID().toString() : requestId;
    }

    /** 获取权限切面已校验的后台用户，避免 Controller 重复解析 JWT。 */
    private BackOfficeTokenVerifier.CurrentUser currentUser() {
        return RbacAuthorizationContext.requirePrincipal(BackOfficeTokenVerifier.CurrentUser.class);
    }
}
