package com.cargo.flashsale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

/** 使用真实 Redis 验证秒杀 Lua 的并发不超售与一人一单 */
class FlashSaleLuaIntegrationTest {
    @Test
    void reservesExactlyAvailableStockUnderConcurrency() throws Exception {
        String host = System.getenv("CARGO_TEST_REDIS_HOST");
        assumeTrue(host != null && !host.isBlank(), "Configure CARGO_TEST_REDIS_HOST to run against a dedicated test Redis");
        int port = Integer.parseInt(System.getenv().getOrDefault("CARGO_TEST_REDIS_PORT", "16379"));
        RedisStandaloneConfiguration configuration = new RedisStandaloneConfiguration(host, port);
        configuration.setUsername(System.getenv().getOrDefault("CARGO_TEST_REDIS_USERNAME", "default"));
        String password = System.getenv("CARGO_TEST_REDIS_PASSWORD");
        if (password != null && !password.isBlank()) {
            configuration.setPassword(password);
        }
        LettuceConnectionFactory connectionFactory=new LettuceConnectionFactory(configuration);
        connectionFactory.afterPropertiesSet();connectionFactory.start();
        StringRedisTemplate redis=new StringRedisTemplate(connectionFactory);redis.afterPropertiesSet();
        String suffix=UUID.randomUUID().toString();String campaign="cargo:test:flash:campaign:"+suffix;
        String buyers="cargo:test:flash:buyers:"+suffix;String prefix="cargo:test:flash:idempotency:"+suffix+":";
        redis.opsForHash().putAll(campaign,java.util.Map.of("status","ACTIVE","startAt","0","endAt","9999999999999","stock","10","fixedPrice","99999"));
        DefaultRedisScript<List> script=new DefaultRedisScript<>();script.setLocation(new ClassPathResource("lua/reserve_flash_sale.lua"));script.setResultType(List.class);
        ExecutorService executor=Executors.newFixedThreadPool(20);
        try {
            List<Callable<String>> requests=new ArrayList<>();
            for(int index=1;index<=100;index++){int customer=index;requests.add(()->String.valueOf(redis.execute(script,List.of(campaign,buyers,prefix+customer),"2000000000000",String.valueOf(customer),"ORDER"+customer,"3600").get(0)));}
            List<Future<String>> futures=executor.invokeAll(requests);
            long accepted=0;for(Future<String> future:futures)if("ACCEPTED".equals(future.get()))accepted++;
            assertEquals(10,accepted);assertEquals("0",redis.opsForHash().get(campaign,"stock"));assertEquals(10,redis.opsForSet().size(buyers));
        } finally {
            executor.shutdownNow();redis.delete(campaign);redis.delete(buyers);connectionFactory.destroy();
        }
    }
}
