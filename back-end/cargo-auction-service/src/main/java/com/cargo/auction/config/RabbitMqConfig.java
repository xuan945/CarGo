package com.cargo.auction.config;

import org.springframework.amqp.core.AnonymousQueue;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;

/**
 * 拍卖实时事件 RabbitMQ 配置
 *
 * 声明平台事件交换机和每个服务实例独有的临时队列。
 * 临时队列确保任意实例都能收到完整事件流并向其本地 WebSocket 会话广播。
 */
@Configuration
public class RabbitMqConfig {
    public static final String EVENT_EXCHANGE = "cargo.events";

    /**
     * 创建平台级主题交换机
     * 已存在时声明操作保持幂等
     */
    @Bean
    public TopicExchange cargoEventExchange() {
        return new TopicExchange(EVENT_EXCHANGE, true, false);
    }

    @Bean
    public MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * 创建当前拍卖服务实例专属的自动删除队列
     * 服务重启后不保留过期的连接节点队列
     */
    @Bean
    public Queue auctionRealtimeQueue() {
        return new AnonymousQueue();
    }

    /**
     * 将所有拍卖实时事件广播给当前实例
     * 具体房间筛选由 WebSocket 会话管理器完成
     */
    @Bean
    public Binding auctionRealtimeBinding(Queue auctionRealtimeQueue, TopicExchange cargoEventExchange) {
        return BindingBuilder.bind(auctionRealtimeQueue)
                .to(cargoEventExchange)
                .with("auction.#");
    }

    /**
     * 绑定竞价接受事件到当前实例
     * 出价路由键以 bid 开头，因此需单独声明绑定
     */
    @Bean
    public Binding auctionBidRealtimeBinding(Queue auctionRealtimeQueue, TopicExchange cargoEventExchange) {
        return BindingBuilder.bind(auctionRealtimeQueue)
                .to(cargoEventExchange)
                .with("bid.accepted");
    }
}
