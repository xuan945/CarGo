package com.cargo.organization.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.organization.dto.InternalMemberScopeResponse;
import com.cargo.organization.dto.InternalOrganizationScopeResponse;
import com.cargo.organization.dto.OrganizationAbacContextResponse;
import com.cargo.organization.entity.Organization;
import com.cargo.organization.entity.OrganizationUserMembership;
import com.cargo.organization.repository.OrganizationRepository;
import com.cargo.organization.repository.OrganizationUserMembershipRepository;
import com.cargo.organization.service.InternalOrganizationService;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 组织服务受信内部业务实现
 *
 * 从组织物化路径和唯一用户组织成员关系生成业务服务可信的组织范围。
 * 本类不处理内部服务令牌，服务身份认证由 Controller 边界完成。
 */
@Service
public class InternalOrganizationServiceImpl implements InternalOrganizationService {
    private final OrganizationRepository organizationRepository;
    private final OrganizationUserMembershipRepository membershipRepository;

    /**
     * 创建组织受信内部业务服务
     */
    public InternalOrganizationServiceImpl(
            OrganizationRepository organizationRepository,
            OrganizationUserMembershipRepository membershipRepository
    ) {
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
    }

    /**
     * 查询组织的业务类型和有效状态
     */
    @Override
    public InternalOrganizationScopeResponse getScope(long organizationId, long tenantId) {
        Organization organization = requireOrganization(organizationId, tenantId);
        String effectiveStatus = isEffectivelyActive(organization) ? "ACTIVE" : "DISABLED";
        return new InternalOrganizationScopeResponse(
                organization.getId(),
                organization.getTenantId(),
                organization.getOrgType(),
                organization.getStoreBusinessType(),
                effectiveStatus
        );
    }

    /**
     * 查询用户是否为目标组织的有效成员
     */
    @Override
    public InternalMemberScopeResponse getMemberScope(
            long organizationId,
            long userId,
            long tenantId
    ) {
        Organization organization = requireOrganization(organizationId, tenantId);
        OrganizationUserMembership membership = membershipRepository
                .findByOrganizationAndUser(organizationId, userId)
                .orElse(null);
        boolean active = isEffectivelyActive(organization)
                && membership != null
                && "ACTIVE".equals(membership.getStatus());
        return new InternalMemberScopeResponse(active);
    }

    /**
     * 查询用户是否为目标组织或其有效子组织成员
     */
    @Override
    public InternalMemberScopeResponse getDescendantMemberScope(
            long organizationId,
            long userId,
            long tenantId
    ) {
        Organization organization = requireOrganization(organizationId, tenantId);
        if (!isEffectivelyActive(organization)) {
            return new InternalMemberScopeResponse(false);
        }

        List<Long> organizationIds = new ArrayList<>();
        organizationIds.add(organizationId);
        organizationIds.addAll(organizationRepository.findEffectiveDescendantIds(tenantId, organizationId));
        boolean active = organizationIds.stream().anyMatch(candidateId -> membershipRepository
                .findByOrganizationAndUser(candidateId, userId)
                .map(item -> "ACTIVE".equals(item.getStatus()))
                .orElse(false));
        return new InternalMemberScopeResponse(active);
    }

    /**
     * 生成用户在当前激活租户内的权威 ABAC 组织上下文
     */
    @Override
    public OrganizationAbacContextResponse getAbacContext(long tenantId, long userId) {
        OrganizationUserMembership membership = membershipRepository.findByTenantAndUser(tenantId, userId)
                .filter(item -> "ACTIVE".equals(item.getStatus()))
                .orElseThrow(() -> new BusinessException(
                        "ACTIVE_ORGANIZATION_MEMBERSHIP_REQUIRED",
                        "用户未加入当前租户的有效组织",
                        HttpStatus.FORBIDDEN
                ));
        Organization organization = requireOrganization(membership.getOrganizationId(), tenantId);
        if (!isEffectivelyActive(organization)) {
            throw new BusinessException(
                    "ORGANIZATION_DISABLED",
                    "用户所在组织已停用",
                    HttpStatus.FORBIDDEN
            );
        }
        return new OrganizationAbacContextResponse(
                organization.getId(),
                organizationRepository.findActiveAncestorIds(tenantId, organization.getId()),
                organizationRepository.findEffectiveDescendantIds(tenantId, organization.getId()),
                organizationRepository.findEffectiveOrganizationIds(tenantId)
        );
    }

    /**
     * 读取当前租户内的组织节点
     */
    private Organization requireOrganization(long organizationId, long tenantId) {
        return organizationRepository.findByIdAndTenantId(organizationId, tenantId)
                .orElseThrow(() -> new BusinessException(
                        "ORGANIZATION_NOT_FOUND",
                        "组织不存在",
                        HttpStatus.NOT_FOUND
                ));
    }

    /**
     * 判断组织自身和祖先链是否全部启用
     */
    private boolean isEffectivelyActive(Organization organization) {
        return organizationRepository.countInactiveAncestors(
                organization.getTenantId(),
                organization.getId(),
                organization.getPath(),
                true
        ) == 0;
    }
}
