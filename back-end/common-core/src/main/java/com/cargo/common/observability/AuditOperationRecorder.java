package com.cargo.common.observability;

/**
 * 服务级访问审计记录边界
 *
 * 通用切面不依赖各服务的令牌格式和 Outbox 表结构，由接入服务负责建立可信身份并
 * 将审计事件写入本服务的事务性 Outbox。
 */
public interface AuditOperationRecorder {

    /**
     * 记录一次已认证的接口访问结果
     * authorizationHeader 仅供服务内建立可信操作人身份，禁止把其原文写入数据库或日志
     */
    void record(
            String authorizationHeader,
            String requestId,
            String action,
            String resourceType,
            String resourceId,
            boolean success
    );
}
