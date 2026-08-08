package com.cargo.permission.service.impl;

import com.cargo.permission.dto.MembershipProjectionEvent;
import com.cargo.permission.casbin.CasbinPolicyReloader;
import com.cargo.permission.repository.PermissionConfigurationRepository;
import com.cargo.permission.service.MembershipProjectionService;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 组织成员关系投影业务实现。
 *
 * 组织服务只负责成员关系；角色绑定由权限配置器直接维护。仅系统初始化事件携带角色列表，
 * 普通成员新增的空列表不能覆盖前端刚保存的角色绑定。
 */
@Service
public class MembershipProjectionServiceImpl implements MembershipProjectionService {
    private final PermissionConfigurationRepository repository;
    private final CasbinPolicyReloader casbinPolicyReloader;

    /**
     * 创建成员关系投影服务。
     * Spring 注入权限关系元组仓储。
     */
    public MembershipProjectionServiceImpl(
            PermissionConfigurationRepository repository,
            CasbinPolicyReloader casbinPolicyReloader
    ) {
        this.repository = repository;
        this.casbinPolicyReloader = casbinPolicyReloader;
    }

    /**
     * 成员失效时撤销角色；系统初始化的显式角色列表才重建角色。
     */
    @Override
    @Transactional
    public void consume(MembershipProjectionEvent event) {
        // 成员被移除或停用时，撤销该组织的全部角色绑定。
        if (!event.active()) {
            repository.deleteUserOrganizationBindings(event.tenantId(), event.userId(), event.organizationId());
            casbinPolicyReloader.reloadAfterCommit();
            return;
        }

        // 普通成员新增的空列表只同步成员关系，不覆盖权限配置器保存的角色绑定。
        List<Long> roleIds = event.roleIds() == null ? List.of() : event.roleIds();
        if (roleIds.isEmpty()) {
            casbinPolicyReloader.reloadAfterCommit();
            return;
        }

        // 租户开通等系统初始化事件明确携带角色列表，使用它重建对应绑定。
        repository.deleteUserOrganizationBindings(event.tenantId(), event.userId(), event.organizationId());
        Set<Long> uniqueRoleIds = Set.copyOf(roleIds);
        for (Long roleId : uniqueRoleIds) {
            repository.insertProjectedBinding(event.tenantId(), event.userId(), event.organizationId(), roleId);
        }
        casbinPolicyReloader.reloadAfterCommit();
    }
}
