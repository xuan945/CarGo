package com.cargo.flashsale.service;

import com.cargo.flashsale.config.FlashSaleProperties;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** 有界生命周期的进程内活动缓存，作为 Redis 之前的一级热点缓存 */
@Component
public class CampaignLocalCache {
    private final long ttlMillis;
    private final Map<Long,Entry> values=new ConcurrentHashMap<>();
    public CampaignLocalCache(FlashSaleProperties properties){ttlMillis=Math.max(1,properties.localCacheSeconds())*1000;}
    public Map<String,String> get(long id){Entry entry=values.get(id);if(entry==null)return null;if(entry.expiresAt()<Instant.now().toEpochMilli()){values.remove(id,entry);return null;}return entry.value();}
    public void put(long id,Map<String,String> value){if(values.size()>10_000)values.entrySet().removeIf(entry->entry.getValue().expiresAt()<Instant.now().toEpochMilli());values.put(id,new Entry(Map.copyOf(value),Instant.now().toEpochMilli()+ttlMillis));}
    public void invalidate(long id){values.remove(id);}
    private record Entry(Map<String,String> value,long expiresAt) { }
}
