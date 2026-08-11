package com.cargo.vehicle.client;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.exception.BusinessException;
import com.cargo.common.time.BusinessTime;
import com.cargo.vehicle.config.PermissionServiceProperties;
import com.cargo.vehicle.dto.AbacDataScope;
import com.cargo.vehicle.dto.OrganizationAbacContext;
import com.cargo.vehicle.token.CurrentUser;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * 权限中心内部客户端
 *
 * 分别执行 RBAC 动作校验和 ABAC 数据范围解析，任一服务故障时默认拒绝。
 */
@Component
public class PermissionClient {
    private final PermissionServiceProperties properties;
    private final RestClient client;
    /** 创建权限中心客户端。 */
    public PermissionClient(PermissionServiceProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.baseUrl()).build();
    }

    /** 要求当前用户在其实际挂载组织上拥有目标动作权限。 */
    public Decision require(CurrentUser user, String action, String resourceType, Long organizationId) {
        try {
            Decision result = client.post()
                    .uri("/internal/authorization/check")
                    .header("X-Internal-Token", properties.internalToken())
                    .body(new Check(user.userId(), user.tenantId(), action, resourceType, organizationId))
                    .retrieve()
                    .body(Decision.class);
            if (result == null || !result.allowed()) {
                throw denied();
            }
            return result;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    /** 解析并校验当前用户对资源生效的 ABAC 组织范围。 */
    public AbacDataScope resolveDataScope(
            CurrentUser user,
            String resourceType,
            OrganizationAbacContext context,
            String requestId
    ) {
        return resolveDataScope(user, resourceType, context, requestId, null, null);
    }

    public AbacDataScope resolveDataScope(CurrentUser user, String resourceType, OrganizationAbacContext context,
                                          String requestId, String clientIp, String userAgent) {
        try {
            String resolvedRequestId = requestId == null || requestId.isBlank()
                    ? UUID.randomUUID().toString()
                    : requestId;
            AbacResolveRequest request = new AbacResolveRequest(
                    user.userId(),
                    user.tenantId(),
                    context.organizationId(),
                    safe(context.ancestorOrganizationIds()),
                    safe(context.descendantOrganizationIds()),
                    safe(context.tenantOrganizationIds()),
                    resourceType,
                    BusinessTime.currentTime().format(DateTimeFormatter.ofPattern("HH:mm"))
            );
            ApiResponse<AbacResolveResult> response = client.post()
                    .uri("/internal/abac/resolve")
                    .header("X-Internal-Token", properties.internalToken())
                    .header("X-Request-Id", resolvedRequestId)
                    .header("X-Original-Client-IP", clientIp == null ? "" : clientIp)
                    .header("X-Original-User-Agent", userAgent == null ? "" : userAgent)
                    .body(request)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
            AbacResolveResult result = response == null ? null : response.data();
            if (result == null || !result.allowed()) {
                throw denied();
            }

            List<Long> organizationIds = trustedOrganizations(result, context);
            List<AbacDataScope.FieldMask> masks = safe(result.fieldMasks()).stream()
                    .map(mask -> new AbacDataScope.FieldMask(mask.fieldName(), mask.maskStrategy()))
                    .toList();
            return new AbacDataScope(
                    result.rowScope(), organizationIds, result.userField(),
                    result.userField() == null ? null : user.userId(), masks
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    /** 限制权限中心返回值只能落在组织服务提供的当前租户范围内。 */
    private List<Long> trustedOrganizations(
            AbacResolveResult result,
            OrganizationAbacContext context
    ) {
        if (result.rowScope() == null) {
            return List.of(context.organizationId());
        }

        Set<Long> trustedTenantOrganizations = new HashSet<>(safe(context.tenantOrganizationIds()));
        List<Long> resolved = safe(result.organizationIds()).stream()
                .filter(trustedTenantOrganizations::contains)
                .distinct()
                .toList();
        if (resolved.isEmpty()) {
            throw denied();
        }
        return resolved;
    }

    /** 将可空集合转换为空集合。 */
    private <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values;
    }

    /** 构造策略拒绝错误。 */
    private BusinessException denied() {
        return new BusinessException(
                "POLICY_DENIED",
                "当前用户没有执行该操作的权限",
                HttpStatus.FORBIDDEN
        );
    }

    /** 构造权限中心不可用错误。 */
    private BusinessException unavailable() {
        return new BusinessException(
                "PERMISSION_SERVICE_UNAVAILABLE",
                "权限中心不可用，拒绝访问车辆数据",
                HttpStatus.SERVICE_UNAVAILABLE
        );
    }

    public record Decision(boolean allowed, String reason) { }

    private record Check(
            long userId,
            long tenantId,
            String action,
            String resourceType,
            Long resourceOrganizationId
    ) { }

    private record AbacResolveRequest(
            long userId,
            long tenantId,
            long organizationId,
            List<Long> ancestorOrganizationIds,
            List<Long> descendantOrganizationIds,
            List<Long> tenantOrganizationIds,
            String resourceType,
            String tenantTime
    ) { }

    private record AbacResolveResult(
            boolean allowed,
            String reason,
            Long packageId,
            String tenantField,
            String organizationField,
            String rowScope,
            String userField,
            List<Long> organizationIds,
            List<FieldMask> fieldMasks
    ) { }

    private record FieldMask(String fieldName, String maskStrategy) { }
}
