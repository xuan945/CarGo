package com.cargo.common.time;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.TimeZone;

/**
 * 平台业务时间工具
 *
 * 所有面向用户的日期、时间段和本地时间计算统一采用北京时间。
 * Instant、JWT 过期时间和缓存 TTL 仍使用 UTC 时间线，以保证跨服务时钟比较正确。
 */
public final class BusinessTime {
    public static final ZoneId ZONE_ID = ZoneId.of("Asia/Shanghai");

    private BusinessTime() {
    }

    /** 在 Spring 初始化前固定 JVM 默认时区，避免第三方库回落到宿主机时区。 */
    public static void forceDefaultZone() {
        System.setProperty("user.timezone", ZONE_ID.getId());
        TimeZone.setDefault(TimeZone.getTimeZone(ZONE_ID));
    }

    /** 获取当前北京时间。 */
    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE_ID);
    }

    /** 获取当前北京时间的日期。 */
    public static LocalDate today() {
        return LocalDate.now(ZONE_ID);
    }

    /** 获取当前北京时间的时刻。 */
    public static LocalTime currentTime() {
        return LocalTime.now(ZONE_ID);
    }
}
