package com.cargo.permission.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Qualifier;

/**
 * 权限服务 RabbitMQ 消费配置。
 *
 * 权限域拥有独立持久化队列，只消费组织成员变化事件，不与其他服务共享消费位点。
 */
@Configuration
public class RabbitMqConfig {
    public static final String EVENT_EXCHANGE = "cargo.events";
    public static final String MEMBERSHIP_QUEUE = "cargo.permission.membership";
    public static final String ORGANIZATION_STATUS_QUEUE = "cargo.permission.organization-status";
    public static final String CATALOG_CHANGED_ROUTING_KEY = "permission.catalog.changed";
    public static final String AUDIT_QUEUE = "cargo.permission.audit";
    public static final String GRAPH_QUEUE = "cargo.permission.graph";
    public static final String GRAPH_RESOURCE_QUEUE = "cargo.permission.graph-resource";

    /**
     * 声明业务事件交换机。
     * 与组织服务使用同名持久化 exchange。
     */
    @Bean
    public TopicExchange cargoEventExchange() {
        return new TopicExchange(EVENT_EXCHANGE, true, false);
    }

    /**
     * 声明权限中心的成员关系投影队列。
     * 队列持久化，服务重启后未消费事件不会丢失。
     */
    @Bean
    public Queue membershipProjectionQueue() {
        return new Queue(MEMBERSHIP_QUEUE, true);
    }

    /**
     * 将所有 membership.changed 事件绑定到权限关系投影队列。
     * 其他组织事件可在后续增加独立消费者。
     */
    @Bean
    public Binding membershipProjectionBinding(
            @Qualifier("membershipProjectionQueue") Queue membershipProjectionQueue,
            TopicExchange cargoEventExchange
    ) {
        return BindingBuilder.bind(membershipProjectionQueue)
                .to(cargoEventExchange)
                .with("membership.changed");
    }

    /**
     * 声明权限中心的组织状态投影队列
     */
    @Bean
    public Queue organizationStatusQueue() {
        return new Queue(ORGANIZATION_STATUS_QUEUE, true);
    }

    /**
     * 将组织状态子树事件绑定到权限投影队列
     */
    @Bean
    public Binding organizationStatusBinding(
            @Qualifier("organizationStatusQueue") Queue organizationStatusQueue,
            TopicExchange cargoEventExchange
    ) {
        return BindingBuilder.bind(organizationStatusQueue)
                .to(cargoEventExchange)
                .with("organization.status.changed");
    }

    /** 声明统一平台审计事件消费队列 */
    @Bean
    public Queue auditQueue() {
        return new Queue(AUDIT_QUEUE, true);
    }

    /** 将 audit.created 事件绑定到平台审计入库队列 */
    @Bean
    public Binding auditBinding(@Qualifier("auditQueue") Queue auditQueue, TopicExchange cargoEventExchange) {
        return BindingBuilder.bind(auditQueue)
                .to(cargoEventExchange)
                .with("audit.created");
    }

    /** 声明组织和成员关系 Neo4j 投影队列 */
    @Bean
    public Queue graphQueue() {
        return new Queue(GRAPH_QUEUE, true);
    }

    /** 将成员关系变化事件绑定到图谱投影队列 */
    @Bean
    public Binding graphMembershipBinding(
            @Qualifier("graphQueue") Queue queue,
            TopicExchange exchange
    ) {
        return BindingBuilder.bind(queue)
                .to(exchange)
                .with("membership.changed");
    }

    /** 将组织状态变化事件绑定到图谱投影队列 */
    @Bean
    public Binding graphOrganizationStatusBinding(
            @Qualifier("graphQueue") Queue queue,
            TopicExchange exchange
    ) {
        return BindingBuilder.bind(queue)
                .to(exchange)
                .with("organization.status.changed");
    }

    /** 声明业务资源 Neo4j 投影队列 */
    @Bean
    public Queue graphResourceQueue() {
        return new Queue(GRAPH_RESOURCE_QUEUE, true);
    }

    /** 将业务资源变化事件绑定到独立图谱投影队列 */
    @Bean
    public Binding graphResourceBinding(
            @Qualifier("graphResourceQueue") Queue queue,
            TopicExchange exchange
    ) {
        return BindingBuilder.bind(queue)
                .to(exchange)
                .with("graph.resource.changed");
    }

    /**
     * 使用 JSON 解码业务事件。
     * 与生产者共享 JSON 消息协议，不使用 Java 原生反序列化。
     */
    @Bean
    public MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
