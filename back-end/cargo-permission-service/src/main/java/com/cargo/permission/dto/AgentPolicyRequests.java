package com.cargo.permission.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Agent 权限沙箱、执行、验证和回滚接口 DTO 集合
 *
 * 所有类型仅承载受信 Python Agent 服务的内部请求，不对应数据库表。
 */
public final class AgentPolicyRequests {
    private AgentPolicyRequests() { }

    /** 权限行为模拟请求。 */
    public record Simulation(
            @NotNull Long tenantId,
            @NotNull Long actorUserId,
            @NotEmpty List<@Valid AgentPolicyBehavior> behaviors
    ) { }

    /** 经人工确认后的权限行为执行请求。 */
    public record Execution(
            @NotNull Long tenantId,
            @NotNull Long actorUserId,
            @NotBlank String runId,
            @NotEmpty List<@Valid AgentPolicyBehavior> behaviors
    ) { }

    /** 权限执行结果验证请求。 */
    public record Verification(
            @NotNull Long tenantId,
            List<@Valid Check> checks
    ) { }

    /** 单个 RBAC 预期判断。 */
    public record Check(
            @NotNull Long userId,
            @NotBlank String permissionCode,
            boolean expectedAllowed,
            Long organizationId
    ) { }

    /** 按执行日志进行逆序回滚的请求。 */
    public record Rollback(
            @NotNull Long tenantId,
            @NotNull Long actorUserId,
            @NotBlank String runId
    ) { }
}
