package com.cargo.auth.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 认证服务 RabbitMQ 消费配置
 *
 * 认证域使用独立持久化队列消费组织停用事件。
 */
@Configuration
public class RabbitMqConfig {
    public static final String EVENT_EXCHANGE = "cargo.events";
    public static final String ORGANIZATION_STATUS_QUEUE = "cargo.auth.organization-status";

    /**
     * 声明共享业务事件交换机
     */
    @Bean
    public TopicExchange cargoEventExchange() {
        return new TopicExchange(EVENT_EXCHANGE, true, false);
    }

    /**
     * 声明认证服务组织状态队列
     */
    @Bean
    public Queue authOrganizationStatusQueue() {
        return new Queue(ORGANIZATION_STATUS_QUEUE, true);
    }

    /**
     * 绑定组织状态变化路由键
     */
    @Bean
    public Binding authOrganizationStatusBinding(
            Queue authOrganizationStatusQueue,
            TopicExchange cargoEventExchange
    ) {
        return BindingBuilder.bind(authOrganizationStatusQueue)
                .to(cargoEventExchange)
                .with("organization.status.changed");
    }

    /**
     * 使用 JSON 编解码跨服务事件
     */
    @Bean
    public MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
