package com.cargo.organization.controller;

import com.cargo.common.exception.BusinessException;
import com.cargo.organization.config.InternalServiceProperties;
import com.cargo.organization.dto.InternalMemberScopeResponse;
import com.cargo.organization.dto.InternalOrganizationScopeResponse;
import com.cargo.organization.dto.OrganizationAbacContextResponse;
import com.cargo.organization.service.InternalOrganizationService;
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
    private final InternalOrganizationService internalOrganizationService;
    private final InternalServiceProperties properties;

    /** 创建内部组织查询接口。 */
    public InternalOrganizationController(
            InternalOrganizationService internalOrganizationService,
            InternalServiceProperties properties
    ) {
        this.internalOrganizationService = internalOrganizationService;
        this.properties = properties;
    }

    /** 返回指定租户内组织的有效状态和类型。 */
    @GetMapping("/{id}/vehicle-scope")
    public InternalOrganizationScopeResponse scope(
            @RequestHeader("X-Internal-Token") String token,
            @RequestParam long tenantId,
            @PathVariable long id
    ) {
        // 内调 token 校验
        verifyToken(token);
        return internalOrganizationService.getScope(id, tenantId);
    }

    /** 返回用户是否为指定组织的启用成员。 */
    @GetMapping("/{organizationId}/memberships/{userId}/scope")
    public InternalMemberScopeResponse memberScope(
            @RequestHeader("X-Internal-Token") String token,
            @RequestParam long tenantId,
            @PathVariable long organizationId,
            @PathVariable long userId
    ) {
        // 内调 token 校验
        verifyToken(token);
        return internalOrganizationService.getMemberScope(organizationId, userId, tenantId);
    }

    /** 返回用户是否为指定组织或其有效子组织的启用成员。 */
    @GetMapping("/{organizationId}/memberships/{userId}/descendant-scope")
    public InternalMemberScopeResponse descendantMemberScope(
            @RequestHeader("X-Internal-Token") String token,
            @RequestParam long tenantId,
            @PathVariable long organizationId,
            @PathVariable long userId
    ) {
        verifyToken(token);
        return internalOrganizationService.getDescendantMemberScope(organizationId, userId, tenantId);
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

        return internalOrganizationService.getAbacContext(tenantId, userId);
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
}
