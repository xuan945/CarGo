package com.cargo.organization.controller;

import com.cargo.common.exception.BusinessException;
import com.cargo.organization.config.InternalServiceProperties;
import com.cargo.organization.dto.OrganizationAbacContextResponse;
import com.cargo.organization.entity.Organization;
import com.cargo.organization.entity.OrganizationUserMembership;
import com.cargo.organization.repository.OrganizationUserMembershipRepository;
import com.cargo.organization.repository.OrganizationRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内调查询组织归属、类型和成员状态的内部接口。
 */
@RestController
@RequestMapping("/internal/organizations")
public class InternalOrganizationController {
    private final OrganizationRepository organizationRepository;
    private final OrganizationUserMembershipRepository membershipRepository;
    private final InternalServiceProperties properties;

    /** 创建内部组织查询接口。 */
    public InternalOrganizationController(
            OrganizationRepository organizationRepository,
            OrganizationUserMembershipRepository membershipRepository,
            InternalServiceProperties properties
    ) {
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.properties = properties;
    }

    /** 返回指定租户内组织的有效状态和类型。 */
    @GetMapping("/{id}/vehicle-scope")
    public Scope scope(
            @RequestHeader("X-Internal-Token") String token,
            @RequestParam long tenantId,
            @PathVariable long id
    ) {
        // 内调 token 校验
        verifyToken(token);
        // 检查并获取所在组织
        Organization organization = requireOrganization(id, tenantId);
        boolean effectivelyActive = isEffectivelyActive(organization);
        return new Scope(
                organization.getId(),
                organization.getTenantId(),
                organization.getOrgType(),
                organization.getStoreBusinessType(),
                effectivelyActive ? "ACTIVE" : "DISABLED"
        );
    }

    /** 返回用户是否为指定组织的启用成员。 */
    @GetMapping("/{organizationId}/memberships/{userId}/scope")
    public MemberScope memberScope(
            @RequestHeader("X-Internal-Token") String token,
            @RequestParam long tenantId,
            @PathVariable long organizationId,
            @PathVariable long userId
    ) {
        // 内调 token 校验
        verifyToken(token);
        // 检查并获取所在组织
        Organization organization = requireOrganization(organizationId, tenantId);
        OrganizationUserMembership membership = membershipRepository.findByOrganizationAndUser(organizationId, userId)
                .orElse(null);
        boolean active = isEffectivelyActive(organization)
                && membership != null
                && "ACTIVE".equals(membership.getStatus());
        return new MemberScope(active);
    }

    /** 返回用户是否为指定组织或其有效子组织的启用成员。 */
    @GetMapping("/{organizationId}/memberships/{userId}/descendant-scope")
    public MemberScope descendantMemberScope(
            @RequestHeader("X-Internal-Token") String token,
            @RequestParam long tenantId,
            @PathVariable long organizationId,
            @PathVariable long userId
    ) {
        verifyToken(token);
        Organization organization=requireOrganization(organizationId,tenantId);
        if (!isEffectivelyActive(organization)) return new MemberScope(false);
        List<Long> organizationIds=new ArrayList<>();
        organizationIds.add(organizationId);
        organizationIds.addAll(organizationRepository.findEffectiveDescendantIds(tenantId,organizationId));
        boolean active=organizationIds.stream().anyMatch(id -> membershipRepository
                .findByOrganizationAndUser(id,userId)
                .map(item -> "ACTIVE".equals(item.getStatus()))
                .orElse(false));
        return new MemberScope(active);
    }

    /**
     * 返回用户在当前租户的权威组织上下文
     * 组织层级由服务端物化路径生成，业务服务不得接受前端传入的范围集合
     */
    @GetMapping("/users/{userId}/abac-context")
    public OrganizationAbacContextResponse abacContext(
            @RequestHeader("X-Internal-Token") String token,
            @RequestParam long tenantId,
            @PathVariable long userId
    ) {
        verifyToken(token);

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
     * 检查组织在租户下是否存在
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

    private void verifyToken(String token) {
        if (properties.token() == null || !properties.token().equals(token)) {
            throw new BusinessException(
                    "INTERNAL_ACCESS_DENIED",
                    "内部服务身份校验失败",
                    HttpStatus.FORBIDDEN
            );
        }
    }

    public record Scope(
            long organizationId,
            long tenantId,
            String orgType,
            String storeBusinessType,
            String status) { }

    public record MemberScope(
            boolean active
    ) { }
}
