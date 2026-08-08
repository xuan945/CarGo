package com.cargo.vehicle.config;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 车辆服务审计事件 RabbitMQ 发布配置。 */
@Configuration
public class RabbitMqConfig {
    public static final String EVENT_EXCHANGE = "cargo.events";

    @Bean
    public TopicExchange cargoEventExchange() {
        return new TopicExchange(EVENT_EXCHANGE, true, false);
    }

    @Bean
    public MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
