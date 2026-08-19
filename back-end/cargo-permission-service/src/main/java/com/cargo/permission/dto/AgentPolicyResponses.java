package com.cargo.permission.dto;

import java.util.List;
import java.util.Map;

/**
 * Agent 权限工具内部响应 DTO 集合
 *
 * 本类型不对应数据库表，只返回模拟问题、预期检查、执行进度和回滚结果。
 */
public final class AgentPolicyResponses {
    private AgentPolicyResponses() { }

    /** 权限行为沙箱分析结果。 */
    public record Simulation(
            boolean allowed,
            List<String> issues,
            List<Map<String, Object>> predictedChanges,
            List<Map<String, Object>> verificationChecks
    ) { }

    /** 权限行为执行结果。 */
    public record Execution(boolean applied, int appliedCount, List<String> behaviorIds) { }

    /** 权限验证结果。 */
    public record Verification(boolean passed, List<CheckResult> results) { }

    /** 单项权限验证结果。 */
    public record CheckResult(
            long userId,
            String permissionCode,
            boolean expectedAllowed,
            boolean actualAllowed,
            boolean passed,
            String reason
    ) { }

    /** 权限回滚结果。 */
    public record Rollback(boolean rolledBack, int rolledBackCount) { }
}
