package com.cargo.permission.service.impl;

import com.cargo.permission.config.PermissionProperties;
import com.cargo.permission.dto.AuthorizationCheckRequest;
import com.cargo.permission.dto.AuthorizationCheckResponse;
import com.cargo.permission.service.AuthorizationService;
import com.cargo.permission.casbin.MySqlCasbinAdapter;
import org.casbin.jcasbin.main.SyncedEnforcer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * jCasbin 授权决策业务实现
 *
 * 将用户、租户、组织、资源和动作构造为 RBAC with domains 请求，
 * 交由线程安全的 SyncedEnforcer 执行。没有匹配策略或决策异常时默认拒绝。
 */
@Service
public class AuthorizationServiceImpl implements AuthorizationService {
    private static final Logger LOGGER = LoggerFactory.getLogger(AuthorizationServiceImpl.class);
    private final SyncedEnforcer enforcer;
    private final PermissionProperties permissionProperties;

    /**
     * 创建 jCasbin 授权决策服务
     * 注入平台超级管理员白名单以支持跨组织管理
     */
    public AuthorizationServiceImpl(
            SyncedEnforcer enforcer,
            PermissionProperties permissionProperties
    ) {
        this.enforcer = enforcer;
        this.permissionProperties = permissionProperties;
    }

    /**
     * 调用 Enforcer 校验用户是否拥有目标资源动作
     * 平台超级管理员身份由不可编辑部署配置直接授予
     */
    @Override
    public AuthorizationCheckResponse check(AuthorizationCheckRequest request) {
        if (permissionProperties.platformSuperAdminUserIds() != null
                && permissionProperties.platformSuperAdminUserIds().contains(request.userId())) {
            return new AuthorizationCheckResponse(true, "PLATFORM_SUPER_ADMIN");
        }

        boolean allowed;
        try {
            String tenant = String.valueOf(request.tenantId());
            String organization = request.resourceOrganizationId() == null ? "TENANT" : String.valueOf(request.resourceOrganizationId());
            String resourceType = request.resourceType().trim().toLowerCase();
            String subject = MySqlCasbinAdapter.user(String.valueOf(request.userId()));
            Set<String> actionCodes = actionCandidates(request.action(), resourceType);
            allowed = actionCodes.stream().anyMatch(actionCode -> enforcer.enforce(
                    subject, tenant, organization,
                    MySqlCasbinAdapter.domain(tenant, organization),
                    resourceType, actionCode));

            // 根组织上的 TENANT 范围角色应覆盖全部下级组织，只允许 TENANT 策略参与第二次判定
            if (!allowed && !"TENANT".equals(organization)) {
                allowed = actionCodes.stream().anyMatch(actionCode -> enforcer.enforce(
                        subject, tenant, "TENANT",
                        MySqlCasbinAdapter.domain(tenant, "TENANT"),
                        resourceType, actionCode));
            }
        } catch (RuntimeException exception) {
            LOGGER.error("jCasbin authorization decision failed", exception);
            allowed = false;
        }
        String reason = allowed ? "ALLOWED" : "POLICY_NOT_MATCHED";
        return new AuthorizationCheckResponse(allowed, reason);
    }

    /** 将兼容期 resource:action 输入规范化为独立动作编码 */
    private String normalizeAction(String action) {
        int separator = action.indexOf(':');
        String value = separator < 0 ? action : action.substring(separator + 1);
        String normalized = value.trim().toUpperCase();
        return switch (normalized) {
            case "SUBMIT", "REVIEW", "SCHEDULE" -> "PUBLISH";
            case "FOLLOW", "MOVE", "DISABLE", "CONFIRM" -> "UPDATE";
            case "REMOVE" -> "DELETE";
            default -> normalized;
        };
    }

    /** 仅兼容线索跟进历史策略，不改变其他资源的授权语义。 */
    private Set<String> actionCandidates(String action, String resourceType) {
        String normalized = normalizeAction(action);
        if (!"sales_lead".equals(resourceType)) return Set.of(normalized);
        int separator = action == null ? -1 : action.indexOf(':');
        String raw = (separator < 0 ? action : action.substring(separator + 1));
        if (raw != null && "FOLLOW".equalsIgnoreCase(raw.trim())) {
            return new LinkedHashSet<>(Set.of(normalized, "FOLLOW"));
        }
        return Set.of(normalized);
    }
}
