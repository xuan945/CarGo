package com.cargo.permission.service.impl;

import com.cargo.permission.config.PermissionProperties;
import com.cargo.permission.dto.AuthorizationCheckRequest;
import com.cargo.permission.dto.AuthorizationCheckResponse;
import com.cargo.permission.service.AuthorizationService;
import com.cargo.permission.casbin.MySqlCasbinAdapter;
import com.cargo.permission.repository.PermissionConfigurationRepository;
import java.util.List;
import org.casbin.jcasbin.main.SyncedEnforcer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * jCasbin 授权决策业务实现
 *
 * 将用户、租户、资源和动作构造为租户域 RBAC 请求，
 * 组织归属不参与 RBAC；数据组织范围由 ABAC 独立解析。
 * 没有匹配策略或决策异常时默认拒绝。
 */
@Service
public class AuthorizationServiceImpl implements AuthorizationService {
    private static final Logger LOGGER = LoggerFactory.getLogger(AuthorizationServiceImpl.class);
    private final SyncedEnforcer enforcer;
    private final PermissionProperties permissionProperties;
    private final PermissionConfigurationRepository configurationRepository;

    /**
     * 创建 jCasbin 授权决策服务
     * 注入平台超级管理员白名单以支持跨组织管理
     */
    public AuthorizationServiceImpl(
            SyncedEnforcer enforcer,
            PermissionProperties permissionProperties,
            PermissionConfigurationRepository configurationRepository
    ) {
        this.enforcer = enforcer;
        this.permissionProperties = permissionProperties;
        this.configurationRepository = configurationRepository;
    }

    /**
     * 调用 Enforcer 校验用户是否拥有目标资源动作
     * 平台超级管理员身份由不可编辑部署配置直接授予
     */
    @Override
    public AuthorizationCheckResponse check(AuthorizationCheckRequest request) {
        // 平台管理员直接返回允许
        if (permissionProperties.platformSuperAdminUserIds() != null
                && permissionProperties.platformSuperAdminUserIds().contains(request.userId())) {
            return new AuthorizationCheckResponse(true, "PLATFORM_SUPER_ADMIN");
        }

        // 规则判断区
        boolean allowed;
        try {
            String tenant = String.valueOf(request.tenantId());
            // RBAC 只判断用户在当前租户持有的角色及其资源动作，不参与组织树范围判定
            String organization = "TENANT";
            String resourceType = request.resourceType().trim().toLowerCase();
            String subject = MySqlCasbinAdapter.user(String.valueOf(request.userId()));
            String actionCode = normalizeAction(request.action());
            allowed = enforcer.enforce(
                    subject, tenant, organization,
                    MySqlCasbinAdapter.domain(tenant, organization),
                    resourceType, actionCode);

        } catch (RuntimeException exception) {
            LOGGER.error("jCasbin authorization decision failed", exception);
            allowed = false;
        }
        String reason = allowed ? "ALLOWED" : "POLICY_NOT_MATCHED";
        return new AuthorizationCheckResponse(allowed, reason);
    }

    /**
     * 查询组织内具备销售线索分配权限的有效用户
     * 角色与授权关联由权限中心统一反查，组织成员范围只限定到目标组织本身
     */
    @Override
    public List<Long> findLeadAssigneeUserIds(long tenantId, long organizationId) {
        return configurationRepository.findActiveLeadAssigneeUserIds(tenantId, organizationId);
    }

    /** 从 resource:action 权限码中提取动作编码，不再做跨动作归并 */
    private String normalizeAction(String action) {
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("权限动作不能为空");
        }
        int separator = action.indexOf(':');
        String value = separator < 0 ? action : action.substring(separator + 1);
        return value.trim().toUpperCase();
    }
}
