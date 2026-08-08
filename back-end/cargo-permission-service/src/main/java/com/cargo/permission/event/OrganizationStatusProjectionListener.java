package com.cargo.permission.event;

import com.cargo.permission.config.RabbitMqConfig;
import com.cargo.permission.dto.OrganizationStatusProjectionEvent;
import com.cargo.permission.service.OrganizationStatusProjectionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 权限中心组织状态事件消费者
 *
 * 将组织停用或恢复事件转换为权限关系子树投影。
 */
@Component
public class OrganizationStatusProjectionListener {
    private final OrganizationStatusProjectionService projectionService;
    private final ObjectMapper objectMapper;

    /**
     * 创建组织状态事件消费者
     */
    public OrganizationStatusProjectionListener(
            OrganizationStatusProjectionService projectionService,
            ObjectMapper objectMapper
    ) {
        this.projectionService = projectionService;
        this.objectMapper = objectMapper;
    }

    /**
     * 消费组织状态变化事件并解析完整子树关系快照
     */
    @RabbitListener(queues = RabbitMqConfig.ORGANIZATION_STATUS_QUEUE)
    public void consume(OrganizationOutboxEvent event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayload());
        List<Long> organizationIds = new ArrayList<>();
        payload.path("organizationIds").forEach(value -> organizationIds.add(value.asLong()));
        List<OrganizationStatusProjectionEvent.Membership> memberships = new ArrayList<>();
        for (JsonNode membership : payload.path("memberships")) {
            List<Long> roleIds = new ArrayList<>();
            membership.path("roleIds").forEach(value -> roleIds.add(value.asLong()));
            memberships.add(new OrganizationStatusProjectionEvent.Membership(
                    membership.path("userId").asLong(),
                    membership.path("organizationId").asLong(),
                    roleIds
            ));
        }
        projectionService.consume(new OrganizationStatusProjectionEvent(
                event.getEventId(),
                event.getTenantId(),
                payload.path("status").asText(),
                organizationIds,
                memberships
        ));
    }
}
