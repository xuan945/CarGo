package com.cargo.permission.service;

import com.cargo.permission.dto.AgentPolicyRequests;
import com.cargo.permission.dto.AgentPolicyResponses;
import java.util.Map;

/** Python Agent 通过受信内调接口使用的权限快照、沙箱、执行、验证与回滚服务。 */
public interface AgentPolicyToolService {
    Map<String, Object> snapshot(long tenantId);
    AgentPolicyResponses.Simulation simulate(AgentPolicyRequests.Simulation request);
    AgentPolicyResponses.Execution execute(AgentPolicyRequests.Execution request);
    AgentPolicyResponses.Verification verify(AgentPolicyRequests.Verification request);
    AgentPolicyResponses.Rollback rollback(AgentPolicyRequests.Rollback request);
}
