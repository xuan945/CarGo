package com.cargo.permission.casbin;

import com.cargo.permission.repository.CasbinAdapterRepository;
import java.util.List;
import org.casbin.jcasbin.model.Model;
import org.casbin.jcasbin.persist.Adapter;
import org.springframework.stereotype.Component;

/**
 * CarGo MySQL 只读 jCasbin Adapter
 *
 * 将 role_permission 策略和 tenant_role_binding 角色绑定加载到 jCasbin。
 * 策略写入仍由角色服务在业务事务内完成，Adapter 禁止直接修改数据库。
 */
@Component
public class MySqlCasbinAdapter implements Adapter {
    private final CasbinAdapterRepository repository;

    public MySqlCasbinAdapter(CasbinAdapterRepository repository) {
        this.repository = repository;
    }

    @Override
    public void loadPolicy(Model model) {
        // 先完整读取数据，查询失败时不向 Model 加载部分策略
        List<CasbinPolicyRule> policies = repository.findActivePolicies();
        List<CasbinGroupingRule> groupingRules = repository.findActiveGroupingRules();

        for (CasbinPolicyRule policy : policies) {
            String tenant = policy.getTenantId() == null ? "*" : String.valueOf(policy.getTenantId());
            model.addPolicy("p", "p", List.of(
                    role(policy.getRoleId()),
                    tenant,
                    policy.getScope(),
                    policy.getResourceType(),
                    policy.getAction()
            ));
        }

        for (CasbinGroupingRule groupingRule : groupingRules) {
            String tenant = String.valueOf(groupingRule.getTenantId());
            String user = user(groupingRule.getUserId());
            String role = role(groupingRule.getRoleId());
            model.addPolicy("g", "g", List.of(
                    user,
                    role,
                    domain(tenant, groupingRule.getOrganizationId())
            ));

            // 组织成员关系同时可用于租户级资源的角色判定
            model.addPolicy("g", "g", List.of(user, role, domain(tenant, "TENANT")));
        }
    }

    @Override
    public void savePolicy(Model model) {
        throw readOnly();
    }

    @Override
    public void addPolicy(String section, String policyType, List<String> rule) {
        throw readOnly();
    }

    @Override
    public void removePolicy(String section, String policyType, List<String> rule) {
        throw readOnly();
    }

    @Override
    public void removeFilteredPolicy(
            String section,
            String policyType,
            int fieldIndex,
            String... fieldValues
    ) {
        throw readOnly();
    }

    public static String user(String userId) {
        return "user:" + userId;
    }

    private static String role(String roleId) {
        return "role:" + roleId;
    }

    public static String domain(String tenantId, String organizationId) {
        return tenantId + ":" + organizationId;
    }

    private UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("Casbin Adapter 仅允许加载策略");
    }
}
