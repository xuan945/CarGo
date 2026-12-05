package com.cargo.lead.dto;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 验证用户级线索规则只限制权限中心标记的组织集合。 */
class AbacDataScopeTest {
    @Test
    void onlyUserRestrictedOrganizationsRequireOwnershipMatch() {
        AbacDataScope scope = new AbacDataScope(
                "MULTI_DIRECTION",
                List.of(36L, 44L, 46L, 47L),
                List.of(44L, 46L, 47L),
                "assignee_user_id",
                4L,
                List.of()
        );

        assertFalse(scope.requiresUserMatch(36L));
        assertTrue(scope.requiresUserMatch(47L));
    }

    @Test
    void organizationLevelRuleNeverRequiresUserOwnershipMatch() {
        AbacDataScope scope = new AbacDataScope(
                "MULTI_DIRECTION",
                List.of(36L, 47L),
                List.of(47L),
                null,
                null,
                List.of()
        );

        assertFalse(scope.requiresUserMatch(36L));
        assertFalse(scope.requiresUserMatch(47L));
    }
}
