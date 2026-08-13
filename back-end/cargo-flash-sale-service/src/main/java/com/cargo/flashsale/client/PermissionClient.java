package com.cargo.flashsale.client;

import com.cargo.common.exception.BusinessException;
import com.cargo.common.api.ApiResponse;
import com.cargo.common.time.BusinessTime;
import com.cargo.flashsale.config.FlashSaleProperties;
import com.cargo.flashsale.dto.AbacFieldMask;
import com.cargo.flashsale.dto.AbacDataScope;
import com.cargo.flashsale.dto.OrganizationAbacContext;
import com.cargo.flashsale.token.BackOfficeTokenVerifier.CurrentUser;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * 秒杀服务的权限中心客户端
 *
 * 所有后台活动与订单管理操作均由权限中心决策，权限服务异常时默认拒绝
 */
@Component
public class PermissionClient {
    private final FlashSaleProperties properties;
    private final RestClient client;

    /** 创建权限中心客户端。 */
    public PermissionClient(FlashSaleProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder()
                .baseUrl(properties.permissionBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    /** 强制执行一项 flash_sale 或 flash_sale_order 权限。 */
    public Decision require(CurrentUser user, String action, Long organizationId) {
        try {
            Decision decision = client.post()
                    .uri("/internal/authorization/check")
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .body(new Check(user.userId(), user.tenantId(), action, resourceType(action), organizationId))
                    .retrieve()
                    .body(Decision.class);
            if (decision == null || !decision.allowed()) {
                throw new BusinessException("POLICY_DENIED", "当前用户没有秒杀管理权限", HttpStatus.FORBIDDEN);
            }
            return decision;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException("PERMISSION_SERVICE_UNAVAILABLE", "权限中心不可用，拒绝操作", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /** 解析秒杀活动的列级敏感字段遮蔽规则。 */
    public List<AbacFieldMask> resolveFieldMasks(
            CurrentUser user,
            OrganizationAbacContext context,
            String resourceType
    ) {
        try {
            ApiResponse<AbacResolveResult> response = client.post()
                    .uri("/internal/abac/resolve")
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .header("X-Request-Id", UUID.randomUUID().toString())
                    .body(new AbacResolveRequest(
                            user.userId(), user.tenantId(), context.organizationId(),
                            safe(context.ancestorOrganizationIds()), safe(context.descendantOrganizationIds()),
                            safe(context.tenantOrganizationIds()), resourceType,
                            BusinessTime.currentTime().format(DateTimeFormatter.ofPattern("HH:mm"))
                    ))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
            AbacResolveResult result = response == null ? null : response.data();
            if (result == null || !result.allowed() || result.fieldMasks() == null) {
                return List.of();
            }
            return result.fieldMasks().stream()
                    .map(item -> new AbacFieldMask(item.fieldName(), item.maskStrategy()))
                    .toList();
        } catch (Exception exception) {
            throw new BusinessException(
                    "PERMISSION_SERVICE_UNAVAILABLE",
                    "权限中心不可用，拒绝操作",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    /**
     * 解析新车父实体的 ABAC 行级范围
     *
     * flash_sale_campaign 是 vehicle 的子实体，活动读取必须继承 vehicle 的
     * 组织范围，而不是只按活动自身创建组织做精确匹配
     */
    public AbacDataScope resolveInheritedVehicleScope(
            CurrentUser user,
            OrganizationAbacContext context
    ) {
        try {
            ApiResponse<AbacResolveResult> response = client.post()
                    .uri("/internal/abac/resolve")
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .header("X-Request-Id", UUID.randomUUID().toString())
                    .body(new AbacResolveRequest(
                            user.userId(),
                            user.tenantId(),
                            context.organizationId(),
                            safe(context.ancestorOrganizationIds()),
                            safe(context.descendantOrganizationIds()),
                            safe(context.tenantOrganizationIds()),
                            "vehicle",
                            BusinessTime.currentTime().format(DateTimeFormatter.ofPattern("HH:mm"))
                    ))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
            AbacResolveResult result = response == null ? null : response.data();
            if (result == null || !result.allowed()) {
                throw denied();
            }
            HashSet<Long> trustedOrganizations = new HashSet<>(safe(context.tenantOrganizationIds()));
            List<Long> organizationIds = safe(result.organizationIds()).stream()
                    .filter(trustedOrganizations::contains)
                    .distinct()
                    .toList();
            if (organizationIds.isEmpty()) {
                throw denied();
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
                    "权限中心不可用，拒绝操作",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    /** 从资源动作编码中提取资源类型。 */
    private String resourceType(String action) {
        return action.substring(0, action.indexOf(':'));
    }

    /** 返回统一的 ABAC 数据范围拒绝错误。 */
    private BusinessException denied() {
        return new BusinessException("POLICY_DENIED", "当前用户没有关联新车车源的数据访问权限", HttpStatus.FORBIDDEN);
    }

    /** 将可空集合转换为空集合。 */
    private <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values;
    }

    private record Check(long userId, long tenantId, String action, String resourceType, Long resourceOrganizationId) { }
    public record Decision(boolean allowed, String reason) { }
    private record AbacResolveRequest(
            long userId,
            long tenantId,
            Long organizationId,
            List<Long> ancestorOrganizationIds,
            List<Long> descendantOrganizationIds,
            List<Long> tenantOrganizationIds,
            String resourceType,
            String tenantTime
    ) { }
    private record AbacResolveResult(
            boolean allowed,
            String rowScope,
            String userField,
            List<Long> organizationIds,
            List<FieldMask> fieldMasks
    ) { }
    private record FieldMask(String fieldName, String maskStrategy) { }
}
