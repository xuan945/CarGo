package com.cargo.permission.controller;

import com.cargo.common.exception.BusinessException;
import com.cargo.permission.config.PermissionProperties;
import com.cargo.permission.dto.AgentPolicyRequests;
import com.cargo.permission.dto.AgentPolicyResponses;
import com.cargo.permission.service.AgentPolicyToolService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Python Agent 调用的受信权限工具控制器
 *
 * 本控制器不接受浏览器 JWT。所有请求必须使用内部服务令牌，权限执行服务还会再次
 * 校验 actorUserId 的 ai_agent:execute 权限。控制器不执行 SQL 或解析模型输出。
 */
@RestController
@RequestMapping("/internal/agent")
public class InternalAgentPolicyController {
    private final PermissionProperties properties;
    private final AgentPolicyToolService service;

    /** 创建 Agent 内部权限工具控制器。 */
    public InternalAgentPolicyController(
            PermissionProperties properties,
            AgentPolicyToolService service
    ) {
        this.properties = properties;
        this.service = service;
    }

    /** 返回指定租户的权限目录、绑定、角色授权和 ABAC 包快照。 */
    @GetMapping("/policy-snapshot")
    public Map<String, Object> snapshot(
            @RequestHeader("X-Internal-Token") String internalToken,
            @RequestParam long tenantId
    ) {
        verifyInternalToken(internalToken);
        return service.snapshot(tenantId);
    }

    /** 在无副作用沙箱中校验权限行为并推算检查样本。 */
    @PostMapping("/policy-simulations")
    public AgentPolicyResponses.Simulation simulate(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody AgentPolicyRequests.Simulation request
    ) {
        verifyInternalToken(internalToken);
        return service.simulate(request);
    }

    /** 事务执行人工确认后的白名单权限行为。 */
    @PostMapping("/policy-executions")
    public AgentPolicyResponses.Execution execute(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody AgentPolicyRequests.Execution request
    ) {
        verifyInternalToken(internalToken);
        return service.execute(request);
    }

    /** 使用真实 Casbin 授权接口验证策略执行结果。 */
    @PostMapping("/policy-verifications")
    public AgentPolicyResponses.Verification verify(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody AgentPolicyRequests.Verification request
    ) {
        verifyInternalToken(internalToken);
        return service.verify(request);
    }

    /** 按服务端持久化的逆操作日志回滚指定 Agent 运行。 */
    @PostMapping("/policy-rollbacks")
    public AgentPolicyResponses.Rollback rollback(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody AgentPolicyRequests.Rollback request
    ) {
        verifyInternalToken(internalToken);
        return service.rollback(request);
    }

    /** 拒绝未携带正确内部服务令牌的调用。 */
    private void verifyInternalToken(String internalToken) {
        String configured = properties.internalToken();
        if (configured == null || configured.isBlank() || !configured.equals(internalToken)) {
            throw new BusinessException(
                    "INTERNAL_ACCESS_DENIED",
                    "内部服务身份校验失败",
                    HttpStatus.FORBIDDEN
            );
        }
    }
}
