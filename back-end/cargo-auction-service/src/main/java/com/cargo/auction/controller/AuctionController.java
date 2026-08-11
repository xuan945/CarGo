package com.cargo.auction.controller;

import com.cargo.auction.config.AuctionProperties;
import com.cargo.auction.client.OrganizationMembershipClient;
import com.cargo.auction.client.PermissionClient;
import com.cargo.auction.dto.AuctionPageResponse;
import com.cargo.auction.dto.AuctionBidPageResponse;
import com.cargo.auction.dto.AuctionResponse;
import com.cargo.auction.dto.BidResponse;
import com.cargo.auction.dto.ConfirmAuctionResultRequest;
import com.cargo.auction.dto.CreateAuctionRequest;
import com.cargo.auction.dto.PlaceBidRequest;
import com.cargo.auction.dto.UpdateAuctionRequest;
import com.cargo.auction.dto.VersionRequest;
import com.cargo.auction.service.AuctionService;
import com.cargo.auction.service.AuctionAbacResponseMapper;
import com.cargo.auction.token.AccessTokenVerifier;
import com.cargo.auction.token.AccessTokenVerifier.CurrentUser;
import com.cargo.common.api.ApiResponse;
import com.cargo.common.exception.BusinessException;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 二手车拍卖 HTTP 控制器
 *
 * 接收拍卖管理、公开详情、竞价、内部结拍和卖方确认请求，
 * 完成 JWT、受信服务令牌、幂等键与统一响应边界处理。
 */
@RestController
@RequestMapping("/api/v1/auctions")
public class AuctionController {
    private final AuctionService service;
    private final AccessTokenVerifier tokenVerifier;
    private final AuctionProperties properties;
    private final PermissionClient permissionClient;
    private final OrganizationMembershipClient organizationClient;

    /** 创建拍卖 HTTP 控制器。 */
    public AuctionController(
            AuctionService service,
            AccessTokenVerifier tokenVerifier,
            AuctionProperties properties,
            PermissionClient permissionClient,
            OrganizationMembershipClient organizationClient
    ) {
        this.service = service;
        this.tokenVerifier = tokenVerifier;
        this.properties = properties;
        this.permissionClient = permissionClient;
        this.organizationClient = organizationClient;
    }

    /** 根据已发布二手车车源创建拍卖草稿。 */
    @PostMapping
    public ApiResponse<AuctionResponse> create(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody CreateAuctionRequest request
    ) {
        CurrentUser user = tokenVerifier.verify(authorization);
        String resolvedRequestId = resolveRequestId(requestId);
        return ApiResponse.success(service.create(user, request, resolvedRequestId), resolvedRequestId);
    }

    /** 编辑拍卖草稿的规则。 */
    @PatchMapping("/{auctionId}")
    public ApiResponse<AuctionResponse> update(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long auctionId,
            @Valid @RequestBody UpdateAuctionRequest request
    ) {
        CurrentUser user = tokenVerifier.verify(authorization);
        String resolvedRequestId = resolveRequestId(requestId);
        return ApiResponse.success(
                service.update(user, auctionId, request, resolvedRequestId),
                resolvedRequestId
        );
    }

    /** 直接发布拍卖草稿，不经过提交和审核。 */
    @PostMapping("/{auctionId}/publish")
    public ApiResponse<AuctionResponse> publish(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long auctionId,
            @Valid @RequestBody VersionRequest request
    ) {
        CurrentUser user = tokenVerifier.verify(authorization);
        String resolvedRequestId = resolveRequestId(requestId);
        return ApiResponse.success(
                service.publish(user, auctionId, request, resolvedRequestId),
                resolvedRequestId
        );
    }

    /** 将已发布但未成交的拍卖下架回草稿。 */
    @PostMapping("/{auctionId}/unpublish")
    public ApiResponse<AuctionResponse> unpublish(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long auctionId,
            @Valid @RequestBody VersionRequest request
    ) {
        CurrentUser user = tokenVerifier.verify(authorization);
        String resolvedRequestId = resolveRequestId(requestId);
        return ApiResponse.success(service.unpublish(user, auctionId, request, resolvedRequestId), resolvedRequestId);
    }

    /** 删除未发布的拍卖草稿。 */
    @DeleteMapping("/{auctionId}")
    public ApiResponse<Void> delete(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long auctionId
    ) {
        CurrentUser user = tokenVerifier.verify(authorization);
        String resolvedRequestId = resolveRequestId(requestId);
        service.delete(user, auctionId, resolvedRequestId);
        return ApiResponse.success(null, resolvedRequestId);
    }

    /** 查询公开拍卖快照，登录卖方可按权限查看管理字段。 */
    @GetMapping("/{auctionId}")
    public ApiResponse<AuctionResponse> detail(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long auctionId,
            HttpServletRequest request
    ) {
        CurrentUser user = tokenVerifier.verifyOptional(authorization);
        String resolvedRequestId = resolveRequestId(requestId);
        AuctionResponse response = service.detail(user, auctionId);
        return ApiResponse.success(mask(user, response, resolvedRequestId, request), resolvedRequestId);
    }

    /** 分页查询组织拍卖管理列表。 */
    @GetMapping
    public ApiResponse<AuctionPageResponse> list(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @RequestParam(required = false) Long organizationId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            HttpServletRequest request
    ) {
        CurrentUser user = tokenVerifier.verifyOptional(authorization);
        String resolvedRequestId = resolveRequestId(requestId);
        AuctionPageResponse result = service.list(user, organizationId, status, page, pageSize);
        if (user == null || user.externalCustomer() || organizationId == null) {
            return ApiResponse.success(result, resolvedRequestId);
        }
        List<com.cargo.auction.dto.AbacFieldMask> masks = masks(user, resolvedRequestId, request);
        AuctionPageResponse masked = new AuctionPageResponse(
                result.items().stream().map(item -> AuctionAbacResponseMapper.mask(item, masks)).toList(),
                result.total(), result.page(), result.pageSize()
        );
        return ApiResponse.success(masked, resolvedRequestId);
    }

    /** 使用用户和拍卖绑定的幂等键提交出价。 */
    @PostMapping("/{auctionId}/bids")
    public ApiResponse<BidResponse> bid(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long auctionId,
            @Valid @RequestBody PlaceBidRequest request
    ) {
        validateIdempotencyKey(idempotencyKey);
        CurrentUser user = tokenVerifier.verify(authorization);
        String resolvedRequestId = resolveRequestId(requestId);
        return ApiResponse.success(
                service.bid(user, auctionId, idempotencyKey, request, resolvedRequestId),
                resolvedRequestId
        );
    }

    /** 按后台权限读取拍卖出价流水。 */
    @GetMapping("/{auctionId}/bids")
    public ApiResponse<AuctionBidPageResponse> listBids(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long auctionId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        CurrentUser user = tokenVerifier.verify(authorization);
        return ApiResponse.success(service.listBids(user, auctionId, page, pageSize), resolveRequestId(requestId));
    }

    /** 供调度器在拍卖到期后幂等结拍。 */
    @PostMapping("/{auctionId}/settle")
    public ApiResponse<AuctionResponse> settle(
            @RequestHeader("X-Internal-Token") String internalToken,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long auctionId
    ) {
        verifyInternalToken(internalToken);
        String resolvedRequestId = resolveRequestId(requestId);
        return ApiResponse.success(service.settle(auctionId, resolvedRequestId), resolvedRequestId);
    }

    /** 卖方确认或拒绝线下成交结果。 */
    @PostMapping("/{auctionId}/confirm-result")
    public ApiResponse<AuctionResponse> confirm(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long auctionId,
            @Valid @RequestBody ConfirmAuctionResultRequest request
    ) {
        CurrentUser user = tokenVerifier.verify(authorization);
        String resolvedRequestId = resolveRequestId(requestId);
        return ApiResponse.success(
                service.confirm(user, auctionId, request, resolvedRequestId),
                resolvedRequestId
        );
    }

    /** 校验幂等键长度，防止无界键空间和数据库截断。 */
    private void validateIdempotencyKey(String value) {
        if (value == null || value.length() < 8 || value.length() > 128) {
            throw new BusinessException(
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key 长度必须为 8 至 128 个字符",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    /** 校验结拍调度器的受信服务令牌。 */
    private void verifyInternalToken(String value) {
        boolean valid = properties.internalToken() != null
                && !properties.internalToken().isBlank()
                && properties.internalToken().equals(value);
        if (!valid) {
            throw new BusinessException(
                    "INTERNAL_ACCESS_DENIED",
                    "内部服务身份校验失败",
                    HttpStatus.FORBIDDEN
            );
        }
    }

    /** 优先使用调用方请求 ID，未传入时生成新值。 */
    private String resolveRequestId(String value) {
        return value == null || value.isBlank() ? UUID.randomUUID().toString() : value;
    }

    private AuctionResponse mask(
            CurrentUser user,
            AuctionResponse response,
            String requestId,
            HttpServletRequest request
    ) {
        if (user == null || user.externalCustomer()) {
            return response;
        }
        return AuctionAbacResponseMapper.mask(response, masks(user, requestId, request));
    }

    private List<com.cargo.auction.dto.AbacFieldMask> masks(
            CurrentUser user,
            String requestId,
            HttpServletRequest request
    ) {
        return permissionClient.resolveFieldMasks(
                user,
                organizationClient.getAbacContext(user.tenantId(), user.userId()),
                requestId,
                request.getRemoteAddr(),
                request.getHeader("User-Agent")
        );
    }
}
