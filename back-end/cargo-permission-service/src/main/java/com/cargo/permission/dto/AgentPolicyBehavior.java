package com.cargo.permission.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Agent 权限执行白名单行为 DTO
 *
 * 本 DTO 不对应数据库表。模型只能提交受支持的 operation 和结构化 before/after，
 * 不能携带 SQL、Mapper 方法名或任意 HTTP 地址。
 *
 * - behaviorId：单次运行内稳定且唯一的幂等行为标识。
 * - operation：REPLACE_ROLE_PERMISSIONS、SAVE_ABAC_PACKAGE 或 DELETE_ABAC_PACKAGE。
 * - target：目标角色或权限包标识。
 * - before：Agent 观察到的修改前快照，仅用于模拟对比，执行时以服务端实时数据为准。
 * - after：期望写入的结构化数据。
 * - reason：生成该行为的业务理由。
 */
public record AgentPolicyBehavior(
        @JsonProperty("behavior_id") @NotBlank String behaviorId,
        @NotBlank String operation,
        @NotNull JsonNode target,
        JsonNode before,
        JsonNode after,
        @NotBlank String reason
) { }
