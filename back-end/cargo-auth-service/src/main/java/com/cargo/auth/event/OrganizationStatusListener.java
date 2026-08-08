package com.cargo.auth.event;

import com.cargo.auth.config.RabbitMqConfig;
import com.cargo.auth.service.SessionRevocationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 组织状态事件认证消费者
 *
 * 组织子树停用后批量撤销受影响成员的登录会话和访问令牌。
 */
@Component
public class OrganizationStatusListener {
    private final SessionRevocationService revocationService;
    private final ObjectMapper objectMapper;

    /**
     * 创建组织状态认证消费者
     */
    public OrganizationStatusListener(
            SessionRevocationService revocationService,
            ObjectMapper objectMapper
    ) {
        this.revocationService = revocationService;
        this.objectMapper = objectMapper;
    }

    /**
     * 消费停用事件并撤销子树成员会话
     */
    @RabbitListener(queues = RabbitMqConfig.ORGANIZATION_STATUS_QUEUE)
    public void consume(OrganizationOutboxEvent event) throws Exception {
        // 从 cargo.auth.organization-status 队列中获取 payload
        JsonNode payload = objectMapper.readTree(event.getPayload());
        if (!"DISABLED".equals(payload.path("status").asText())) {
            return;
        }
        // 获取停用 userId 列表
        List<Long> userIds = new ArrayList<>();
        payload.path("userIds").forEach(value -> userIds.add(value.asLong()));
        if (!userIds.isEmpty()) {
            revocationService.revokeUsers(userIds);
        }
    }
}
