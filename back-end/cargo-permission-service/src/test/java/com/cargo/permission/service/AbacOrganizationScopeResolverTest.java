package com.cargo.permission.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 验证父组织、本层组织和子组织的全部可见与用户级可见组合。 */
class AbacOrganizationScopeResolverTest {
    @Test
    void allDirectionsResolveDataOrganizationsFromCurrentUserView() {
        AbacOrganizationScopeResolver.Scope scope = AbacOrganizationScopeResolver.resolve(
                20L, List.of(10L, 1L), List.of(30L, 40L),
                "ALL", "ALL", "ALL"
        );

        assertEquals(List.of(20L, 10L, 1L, 30L, 40L), scope.organizationIds());
        assertEquals(List.of(), scope.userRestrictedOrganizationIds());
    }

    @Test
    void userModesOnlyRestrictTheirOwnDirections() {
        AbacOrganizationScopeResolver.Scope scope = AbacOrganizationScopeResolver.resolve(
                20L, List.of(10L, 1L), List.of(30L, 40L),
                "USER", "ALL", "USER"
        );

        assertEquals(List.of(20L, 10L, 1L, 30L, 40L), scope.organizationIds());
        assertEquals(List.of(10L, 1L, 30L, 40L), scope.userRestrictedOrganizationIds());
    }

    @Test
    void disabledDirectionsDoNotContributeOrganizations() {
        AbacOrganizationScopeResolver.Scope scope = AbacOrganizationScopeResolver.resolve(
                20L, List.of(10L, 1L), List.of(30L, 40L),
                "NONE", "ALL", "NONE"
        );

        assertEquals(List.of(20L), scope.organizationIds());
        assertEquals(List.of(), scope.userRestrictedOrganizationIds());
    }
}
