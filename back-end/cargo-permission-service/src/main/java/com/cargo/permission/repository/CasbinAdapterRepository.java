package com.cargo.permission.repository;

import com.cargo.permission.casbin.CasbinGroupingRule;
import com.cargo.permission.casbin.CasbinPolicyRule;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * jCasbin Adapter 数据访问边界
 *
 * 批量读取启用的 p 策略和 g 角色关系。
 */
@Mapper
public interface CasbinAdapterRepository {
    @Select("""
            SELECT role_permission.tenant_id AS tenantId,
                   CAST(role_permission.role_id AS CHAR) AS roleId,
                   role_permission.resource_type AS resourceType,
                   role_permission.action_code AS action,
                   'TENANT' AS scope
            FROM role_permission
            JOIN role ON role.id = role_permission.role_id
            JOIN permission_resource_action
              ON permission_resource_action.resource_type = role_permission.resource_type
             AND permission_resource_action.action_code = role_permission.action_code
            JOIN permission_resource
              ON permission_resource.resource_type = role_permission.resource_type
             AND permission_resource.status = 'ACTIVE'
            JOIN permission_action
              ON permission_action.action_code = role_permission.action_code
             AND permission_action.status = 'ACTIVE'
            WHERE 1 = 1
              AND role.status = 'ACTIVE'
              AND role.deleted_at IS NULL
            ORDER BY role_permission.id
            """)
    List<CasbinPolicyRule> findActivePolicies();

    @Select("""
            SELECT tenant_role_binding.tenant_id AS tenantId,
                   CAST(tenant_role_binding.user_id AS CHAR) AS userId,
                   CAST(tenant_role_binding.role_id AS CHAR) AS roleId,
                   CAST(tenant_role_binding.organization_id AS CHAR) AS organizationId
            FROM tenant_role_binding
            JOIN role ON role.id = tenant_role_binding.role_id
            WHERE tenant_role_binding.status = 'ACTIVE'
              AND role.status = 'ACTIVE'
              AND role.deleted_at IS NULL
            ORDER BY tenant_role_binding.id
            """)
    List<CasbinGroupingRule> findActiveGroupingRules();
}
