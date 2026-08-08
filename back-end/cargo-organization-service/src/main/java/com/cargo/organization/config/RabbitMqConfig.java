package com.cargo.organization.config;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 组织服务 RabbitMQ 发布配置。
 *
 * 所有领域事件发送到持久化 topic exchange cargo.events，由不同消费域按路由键绑定队列。
 */
@Configuration
public class RabbitMqConfig {
    public static final String EVENT_EXCHANGE = "cargo.events";

    /**
     * 创建持久化业务事件交换机。
     * 交换机由 RabbitMQ 统一承载组织、车辆、拍卖等领域事件。
     */
    @Bean
    public TopicExchange cargoEventExchange() {
        return new TopicExchange(EVENT_EXCHANGE, true, false);
    }

    /**
     * 使用 JSON 编码领域事件。
     * 禁止 Java 原生序列化，确保不同服务可独立演进和消费消息。
     */
    @Bean
    public MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
