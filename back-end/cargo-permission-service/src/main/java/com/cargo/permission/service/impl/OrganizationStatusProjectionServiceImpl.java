package com.cargo.permission.service.impl;

import com.cargo.permission.casbin.CasbinPolicyReloader;
import com.cargo.permission.dto.OrganizationStatusProjectionEvent;
import com.cargo.permission.repository.PermissionConfigurationRepository;
import com.cargo.permission.service.OrganizationStatusProjectionService;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 组织状态子树关系投影业务实现
 *
 * 先撤销整个子树的角色关系，再恢复状态变化后仍有效的成员关系，
 * 保证停用祖先时下级授权同步失效，恢复时不恢复已停用成员。
 */
@Service
public class OrganizationStatusProjectionServiceImpl implements OrganizationStatusProjectionService {
    private final PermissionConfigurationRepository repository;
    private final CasbinPolicyReloader casbinPolicyReloader;

    /**
     * 创建组织状态投影服务
     */
    public OrganizationStatusProjectionServiceImpl(
            PermissionConfigurationRepository repository,
            CasbinPolicyReloader casbinPolicyReloader
    ) {
        this.repository = repository;
        this.casbinPolicyReloader = casbinPolicyReloader;
    }

    /**
     * 消费组织状态子树事件并刷新 Casbin 内存策略
     */
    @Override
    @Transactional
    public void consume(OrganizationStatusProjectionEvent event) {
        List<Long> organizationIds = event.organizationIds() == null ? List.of() : event.organizationIds();
        if (!organizationIds.isEmpty()) {
            repository.deleteOrganizationBindings(event.tenantId(), organizationIds);
        }

        List<OrganizationStatusProjectionEvent.Membership> memberships = event.memberships() == null
                ? List.of()
                : event.memberships();
        for (OrganizationStatusProjectionEvent.Membership membership : memberships) {
            Set<Long> roleIds = membership.roleIds() == null ? Set.of() : Set.copyOf(membership.roleIds());
            for (Long roleId : roleIds) {
                repository.insertProjectedBinding(event.tenantId(), membership.userId(), membership.organizationId(), roleId);
            }
        }
        casbinPolicyReloader.reloadAfterCommit();
    }
}
