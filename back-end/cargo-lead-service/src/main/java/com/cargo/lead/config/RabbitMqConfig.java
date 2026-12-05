package com.cargo.lead.config;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 线索服务统一领域事件 RabbitMQ 配置
 *
 * 线索审计和图谱事件通过同一个持久化 Topic Exchange 发布，由不同路由键分发。
 */
@Configuration
public class RabbitMqConfig {
    public static final String EVENT_EXCHANGE = "cargo.events";

    /** 创建跨服务共享的持久化领域事件交换机 */
    @Bean
    public TopicExchange cargoEventExchange() {
        return new TopicExchange(EVENT_EXCHANGE, true, false);
    }

    /** 使用 JSON 序列化稳定的跨服务事件 DTO */
    @Bean
    public MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
