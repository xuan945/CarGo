package com.cargo.flashsale.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 秒杀可靠订单队列基础设施配置
 *
 * Redis Lua 预占库存成功后向持久化队列投递订单消息，由消费者异步完成数据库落库。
 */
@Configuration
public class FlashSaleInfrastructureConfig {
    public static final String ORDER_EXCHANGE = "cargo.flash-sale";
    public static final String ORDER_QUEUE = "cargo.flash-sale.orders";
    public static final String ORDER_ROUTING_KEY = "order.reserved";

    /** 创建持久化秒杀订单交换机 */
    @Bean
    public DirectExchange flashSaleExchange() {
        return new DirectExchange(ORDER_EXCHANGE, true, false);
    }

    /** 创建持久化秒杀订单队列 */
    @Bean
    public Queue flashSaleOrderQueue() {
        return new Queue(ORDER_QUEUE, true);
    }

    /** 将库存预占路由键绑定到订单持久化队列 */
    @Bean
    public Binding flashSaleOrderBinding(
            Queue flashSaleOrderQueue,
            DirectExchange flashSaleExchange
    ) {
        return BindingBuilder.bind(flashSaleOrderQueue)
                .to(flashSaleExchange)
                .with(ORDER_ROUTING_KEY);
    }

    /** 使用 JSON 作为生产者和消费者之间的稳定消息格式 */
    @Bean
    public MessageConverter flashSaleMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
