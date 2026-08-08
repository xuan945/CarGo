package com.cargo.permission.event;

import com.cargo.permission.config.RabbitMqConfig;
import com.cargo.permission.dto.MembershipProjectionEvent;
import com.cargo.permission.service.MembershipProjectionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 权限中心 RabbitMQ 成员事件消费者。
 *
 * 监听组织服务发布的 membership.changed 事件，解析载荷并同步权限服务角色绑定
 */
@Component
public class MembershipProjectionListener {
    private final MembershipProjectionService membershipProjectionService;
    private final ObjectMapper objectMapper;

    /**
     * 创建成员投影消息监听器。
     * Spring 注入投影业务服务和 JSON 解析器。
     */
    public MembershipProjectionListener(
            MembershipProjectionService membershipProjectionService,
            ObjectMapper objectMapper
    ) {
        this.membershipProjectionService = membershipProjectionService;
        this.objectMapper = objectMapper;
    }

    /**
     * 消费一条组织成员变化消息。
     * 消费成功才会确认消息，异常会交给 RabbitMQ 重试或死信处理。
     */
    @RabbitListener(queues = RabbitMqConfig.MEMBERSHIP_QUEUE)
    public void consume(OrganizationOutboxEvent event) throws Exception {
        // 只处理绑定到本队列的成员事件，避免错误载荷污染关系投影
        if (!"membership.changed".equals(event.getEventType())) {
            return;
        }
        JsonNode payload = objectMapper.readTree(event.getPayload());
        List<Long> roleIds = new ArrayList<>();
        for (JsonNode roleId : payload.path("roleIds")) {
            roleIds.add(roleId.asLong());
        }
        MembershipProjectionEvent projectionEvent = new MembershipProjectionEvent(
                event.getEventId(), event.getTenantId(), "MEMBERSHIP_CHANGED",
                payload.path("userId").asLong(), payload.path("organizationId").asLong(),
                payload.path("active").asBoolean(), roleIds
        );
        membershipProjectionService.consume(projectionEvent);
    }
}
