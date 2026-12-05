package com.cargo.flashsale.service;

import com.cargo.flashsale.config.FlashSaleProperties;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 秒杀活动进程内一级缓存
 *
 * 缓存位于 Redis 之前，只保存可公开读取的活动快照。缓存采用短 TTL，服务重启后
 * 可以安全丢失；活动变更时由业务服务显式失效，不作为库存或订单的事实来源。
 */
@Component
public class CampaignLocalCache {
    private final long ttlMillis;
    private final Map<Long, Entry> values = new ConcurrentHashMap<>();

    /** 根据配置创建本地缓存，并保证 TTL 至少为一秒 */
    public CampaignLocalCache(FlashSaleProperties properties) {
        ttlMillis = Math.max(1, properties.localCacheSeconds()) * 1_000L;
    }

    /** 返回未过期的活动快照；不存在或已过期时返回 null */
    public Map<String, String> get(long campaignId) {
        Entry entry = values.get(campaignId);
        if (entry == null) {
            return null;
        }

        long currentTime = Instant.now().toEpochMilli();
        if (entry.expiresAt() < currentTime) {
            // 条件删除避免覆盖并发线程刚写入的新缓存值
            values.remove(campaignId, entry);
            return null;
        }
        return entry.value();
    }

    /** 写入不可变活动快照，并在缓存较大时顺带清理过期项 */
    public void put(long campaignId, Map<String, String> value) {
        long currentTime = Instant.now().toEpochMilli();
        if (values.size() > 10_000) {
            values.entrySet().removeIf(
                    entry -> entry.getValue().expiresAt() < currentTime
            );
        }
        values.put(
                campaignId,
                new Entry(Map.copyOf(value), currentTime + ttlMillis)
        );
    }

    /** 在活动发布、修改、下架或删除后移除旧快照 */
    public void invalidate(long campaignId) {
        values.remove(campaignId);
    }

    /** 单个不可变缓存条目，expiresAt 使用 Unix 毫秒时间戳 */
    private record Entry(Map<String, String> value, long expiresAt) {
    }
}
