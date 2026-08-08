package com.cargo.flashsale.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 秒杀本地缓存与可靠订单队列基础设施 */
@Configuration
public class FlashSaleInfrastructureConfig {
    public static final String ORDER_EXCHANGE="cargo.flash-sale";
    public static final String ORDER_QUEUE="cargo.flash-sale.orders";
    public static final String ORDER_ROUTING_KEY="order.reserved";
    @Bean public DirectExchange flashSaleExchange(){return new DirectExchange(ORDER_EXCHANGE,true,false);}
    @Bean public Queue flashSaleOrderQueue(){return new Queue(ORDER_QUEUE,true);}
    @Bean public Binding flashSaleOrderBinding(Queue flashSaleOrderQueue,DirectExchange flashSaleExchange){return BindingBuilder.bind(flashSaleOrderQueue).to(flashSaleExchange).with(ORDER_ROUTING_KEY);}
    @Bean public MessageConverter flashSaleMessageConverter(){return new Jackson2JsonMessageConverter();}
}
