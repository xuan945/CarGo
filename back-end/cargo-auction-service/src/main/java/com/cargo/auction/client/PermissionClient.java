package com.cargo.auction.client;

import com.cargo.auction.config.AuctionProperties;
import com.cargo.auction.dto.AbacFieldMask;
import com.cargo.auction.dto.AbacDataScope;
import com.cargo.auction.dto.OrganizationAbacContext;
import com.cargo.auction.token.AccessTokenVerifier.CurrentUser;
import com.cargo.common.api.ApiResponse;
import com.cargo.common.exception.BusinessException;
import com.cargo.common.time.BusinessTime;
import java.util.List;
import java.util.HashSet;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 权限中心客户端，授权服务故障时默认拒绝。 */
@Component
public class PermissionClient {
    private final AuctionProperties properties;
    private final RestClient client;

    public PermissionClient(AuctionProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.permissionBaseUrl()).build();
    }

    public Decision require(CurrentUser user, String action, Long organizationId) {
        Decision decision = check(user, action, organizationId);
        if (!decision.allowed()) {
            throw new BusinessException("POLICY_DENIED", "当前用户没有拍卖操作权限", HttpStatus.FORBIDDEN);
        }
        return decision;
    }

    public boolean allowed(CurrentUser user, String action, Long organizationId) {
        return check(user, action, organizationId).allowed();
    }

    /** 请求权限中心，并保留决策原因供后续 ABAC 识别平台超级管理员。 */
    private Decision check(CurrentUser user, String action, Long organizationId) {
        try {
            Decision decision = client.post()
                    .uri("/internal/authorization/check")
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .body(new Check(user.userId(), user.tenantId(), action, resourceType(action), organizationId))
                    .retrieve()
                    .body(Decision.class);
            return decision == null ? new Decision(false, "POLICY_DENIED") : decision;
        } catch (Exception exception) {
            throw new BusinessException(
                    "PERMISSION_SERVICE_UNAVAILABLE",
                    "权限中心不可用，拒绝操作",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    /** 解析指定拍卖资源的列级脱敏指令。 */
    public List<AbacFieldMask> resolveFieldMasks(
            CurrentUser user,
            OrganizationAbacContext context,
            String requestId,
            String clientIp,
            String userAgent
    ) {
        try {
            ApiResponse<AbacResult> response = client.post()
                    .uri("/internal/abac/resolve")
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .header("X-Request-Id", requestId == null ? UUID.randomUUID().toString() : requestId)
                    .header("X-Original-Client-IP", clientIp == null ? "" : clientIp)
                    .header("X-Original-User-Agent", userAgent == null ? "" : userAgent)
                    .body(new AbacRequest(
                            user.userId(), user.tenantId(), context.organizationId(),
                            context.ancestorOrganizationIds(), context.descendantOrganizationIds(),
                            context.tenantOrganizationIds(), "auction", BusinessTime.currentTime().toString()
                    ))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
            AbacResult result = response == null ? null : response.data();
            if (result == null || !result.allowed()) {
                return List.of();
            }
            return result.fieldMasks() == null ? List.of() : result.fieldMasks().stream()
                    .map(item -> new AbacFieldMask(item.fieldName(), item.maskStrategy()))
                    .toList();
        } catch (Exception exception) {
            throw new BusinessException(
                    "PERMISSION_SERVICE_UNAVAILABLE",
                    "权限校验暂时不可用，请稍后重试",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    /**
     * 解析关联父实体的可信组织范围
     *
     * 拍卖表通过 pre_owned_vehicle_id 继承二手车车源的行级规则，
     * 因此不能按 auction 自身的组织字段重新解析另一套策略
     */
    public AbacDataScope resolveInheritedScope(
            CurrentUser user,
            String parentResourceType,
            OrganizationAbacContext context,
            String requestId
    ) {
        try {
            ApiResponse<AbacScopeResult> response = client.post()
                    .uri("/internal/abac/resolve")
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .header("X-Request-Id", requestId == null ? UUID.randomUUID().toString() : requestId)
                    .body(new AbacRequest(
                            user.userId(), user.tenantId(), context.organizationId(),
                            context.ancestorOrganizationIds(), context.descendantOrganizationIds(),
                            context.tenantOrganizationIds(), parentResourceType,
                            BusinessTime.currentTime().format(DateTimeFormatter.ofPattern("HH:mm"))
                    ))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
            AbacScopeResult result = response == null ? null : response.data();
            if (result == null || !result.allowed()) {
                throw new BusinessException("POLICY_DENIED", "当前用户没有关联车源的数据访问权限", HttpStatus.FORBIDDEN);
            }

            HashSet<Long> trustedOrganizations = new HashSet<>(safe(context.tenantOrganizationIds()));
            List<Long> organizationIds = safe(result.organizationIds()).stream()
                    .filter(trustedOrganizations::contains)
                    .distinct()
                    .toList();
            if (organizationIds.isEmpty()) {
                throw new BusinessException("POLICY_DENIED", "关联车源的数据范围为空", HttpStatus.FORBIDDEN);
            }
            return new AbacDataScope(
                    result.rowScope(), organizationIds, result.userField(),
                    result.userField() == null ? null : user.userId()
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(
                    "PERMISSION_SERVICE_UNAVAILABLE",
                    "权限校验暂时不可用，请稍后重试",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    /** 将可空集合转换为空集合。 */
    private <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values;
    }

    private record Check(
            long userId,
            long tenantId,
            String action,
            String resourceType,
            Long resourceOrganizationId
    ) { }

    /** 从资源动作编码提取权限中心登记的资源类型 */
    private String resourceType(String action) {
        int separatorIndex = action.indexOf(':');
        if (separatorIndex <= 0) {
            throw new IllegalArgumentException("权限动作编码必须使用资源:动作格式");
        }
        return action.substring(0, separatorIndex);
    }

    public record Decision(boolean allowed, String reason) { }
    private record AbacRequest(
            long userId, long tenantId, long organizationId,
            List<Long> ancestorOrganizationIds, List<Long> descendantOrganizationIds,
            List<Long> tenantOrganizationIds, String resourceType, String tenantTime
    ) { }
    private record AbacResult(boolean allowed, List<FieldMask> fieldMasks) { }
    private record AbacScopeResult(boolean allowed, String rowScope, String userField, List<Long> organizationIds) { }
    private record FieldMask(String fieldName, String maskStrategy) { }
}
