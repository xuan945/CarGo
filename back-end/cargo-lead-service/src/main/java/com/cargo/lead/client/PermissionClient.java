package com.cargo.lead.client;

import com.cargo.common.exception.BusinessException;
import com.cargo.common.time.BusinessTime;
import com.cargo.lead.config.LeadProperties;
import com.cargo.lead.token.AccessTokenVerifier.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import com.cargo.common.api.ApiResponse;
import org.springframework.core.ParameterizedTypeReference;
import com.cargo.lead.dto.AbacFieldMask;
import com.cargo.lead.dto.OrganizationAbacContext;
import com.cargo.lead.dto.AbacDataScope;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** 权限中心客户端，服务不可用时按拒绝处理。 */
@Component
public class PermissionClient {
    private final LeadProperties properties;
    private final RestClient client;

    /** 创建权限中心客户端。 */
    public PermissionClient(LeadProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.permissionBaseUrl()).build();
    }

    /** 要求当前用户具备指定线索权限。 */
    public void require(CurrentUser user, String action, long organizationId) {
        if (!allowed(user, action, organizationId)) {
            throw new BusinessException("POLICY_DENIED", "当前用户没有线索操作权限", HttpStatus.FORBIDDEN);
        }
    }

    /** 返回权限决策，用于联系方式字段级授权。 */
    public boolean allowed(CurrentUser user, String action, long organizationId) {
        return allowed(user.userId(), user.tenantId(), action, organizationId);
    }

    /** 判断候选门店成员是否具备线索跟进权限。 */
    public boolean canFollowLead(long tenantId, long userId, long organizationId) {
        return allowed(userId, tenantId, "sales_lead:follow", organizationId);
    }

    /**
     * 返回车辆所属组织中可自动分配线索的候选用户
     * 权限中心按组织成员、角色绑定和 sales_lead:assign 授权联合筛选
     */
    public List<Long> findLeadAssigneeUserIds(long tenantId, long organizationId) {
        try {
            Long[] userIds = client.get()
                    .uri(builder -> builder
                            .path("/internal/authorization/lead-assignees")
                            .queryParam("tenantId", tenantId)
                            .queryParam("organizationId", organizationId)
                            .build())
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .retrieve()
                    .body(Long[].class);
            return userIds == null ? List.of() : List.of(userIds);
        } catch (Exception exception) {
            throw new BusinessException(
                    "PERMISSION_SERVICE_UNAVAILABLE",
                    "无法查询线索自动分配候选人",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    public List<AbacFieldMask> resolveFieldMasks(long userId, long tenantId, OrganizationAbacContext context, String requestId, String ip, String userAgent) {
        try {
            ApiResponse<AbacResult> response = client.post().uri("/internal/abac/resolve").header("X-Internal-Token", properties.permissionInternalToken()).header("X-Request-Id", requestId == null ? UUID.randomUUID().toString() : requestId).header("X-Original-Client-IP", ip == null ? "" : ip).header("X-Original-User-Agent", userAgent == null ? "" : userAgent).body(new AbacRequest(userId, tenantId, context.organizationId(), context.ancestorOrganizationIds(), context.descendantOrganizationIds(), context.tenantOrganizationIds(), "sales_lead", BusinessTime.currentTime().toString())).retrieve().body(new ParameterizedTypeReference<>() { });
            AbacResult result = response == null ? null : response.data();
            return result == null || result.fieldMasks() == null ? List.of() : result.fieldMasks().stream().map(item -> new AbacFieldMask(item.fieldName(), item.maskStrategy())).toList();
        } catch (Exception exception) { throw new BusinessException("PERMISSION_SERVICE_UNAVAILABLE", "权限校验暂时不可用，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE); }
    }

    /** 解析销售线索的可信组织数据范围。 */
    public AbacDataScope resolveDataScope(CurrentUser user, OrganizationAbacContext context, String requestId) {
        try {
            ApiResponse<AbacResult> response = client.post()
                    .uri("/internal/abac/resolve")
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .header("X-Request-Id", requestId == null ? UUID.randomUUID().toString() : requestId)
                    .body(new AbacRequest(
                            user.userId(), user.tenantId(), context.organizationId(),
                            safe(context.ancestorOrganizationIds()), safe(context.descendantOrganizationIds()),
                            safe(context.tenantOrganizationIds()), "sales_lead", BusinessTime.currentTime().toString()
                    ))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
            AbacResult result = response == null ? null : response.data();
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
            List<Long> userRestrictedOrganizationIds = safe(result.userRestrictedOrganizationIds()).stream()
                    .filter(organizationIds::contains)
                    .distinct()
                    .toList();
            return new AbacDataScope(
                    result.rowScope(), organizationIds, userRestrictedOrganizationIds, result.userField(),
                    result.userField() == null ? null : user.userId()
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException("PERMISSION_SERVICE_UNAVAILABLE", "权限校验暂时不可用，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values;
    }

    private BusinessException denied() {
        return new BusinessException("POLICY_DENIED", "当前用户没有销售线索数据访问权限", HttpStatus.FORBIDDEN);
    }

    /** 使用指定用户与租户上下文向权限中心请求决策。 */
    private boolean allowed(long userId, long tenantId, String action, long organizationId) {
        return check(userId, tenantId, action, organizationId);
    }

    private boolean check(long userId, long tenantId, String action, long organizationId) {
        try {
            Decision decision = client.post()
                    .uri("/internal/authorization/check")
                    .header("X-Internal-Token", properties.permissionInternalToken())
                    .body(new Check(userId, tenantId, action, resourceType(action), organizationId))
                    .retrieve()
                    .body(Decision.class);
            return decision != null && decision.allowed();
        } catch (Exception exception) {
            throw new BusinessException(
                    "PERMISSION_SERVICE_UNAVAILABLE",
                    "权限中心不可用，拒绝操作",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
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

    private record Decision(boolean allowed, String reason) { }
    private record AbacRequest(long userId, long tenantId, long organizationId, List<Long> ancestorOrganizationIds, List<Long> descendantOrganizationIds, List<Long> tenantOrganizationIds, String resourceType, String tenantTime) { }
    private record AbacResult(
            boolean allowed,
            String rowScope,
            String userField,
            List<Long> organizationIds,
            List<Long> userRestrictedOrganizationIds,
            List<FieldMask> fieldMasks
    ) { }
    private record FieldMask(String fieldName, String maskStrategy) { }
}
