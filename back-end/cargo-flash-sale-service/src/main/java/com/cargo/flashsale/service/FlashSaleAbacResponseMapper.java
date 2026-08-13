package com.cargo.flashsale.service;

import com.cargo.flashsale.dto.AbacFieldMask;
import com.cargo.flashsale.dto.FlashSaleCampaignResponse;
import com.cargo.flashsale.dto.FlashSaleOrderRecordResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * 秒杀管理端 ABAC 列级响应映射器
 *
 * DTO 中价格使用数值类型，不能返回字符串掩码，因此全部遮蔽统一返回 null，
 * 部分遮蔽返回零值，确保不会向管理端泄露原始金额。
 */
public final class FlashSaleAbacResponseMapper {
    private FlashSaleAbacResponseMapper() {
    }

    /** 将活动字段遮蔽规则应用到后台活动响应。 */
    public static FlashSaleCampaignResponse campaign(
            FlashSaleCampaignResponse value,
            List<AbacFieldMask> masks
    ) {
        BigDecimal fixedPrice = maskNumber(value.fixedPrice(), masks, "fixed_price");
        return new FlashSaleCampaignResponse(
                value.id(), value.vehicleId(), value.title(), fixedPrice,
                value.totalStock(), value.remainingStock(), value.startAt(), value.endAt(),
                value.status(), value.version()
        );
    }

    /** 将订单字段遮蔽规则应用到后台订单响应。 */
    public static FlashSaleOrderRecordResponse order(
            FlashSaleOrderRecordResponse value,
            List<AbacFieldMask> masks
    ) {
        BigDecimal fixedPrice = maskNumber(value.fixedPrice(), masks, "fixed_price");
        return new FlashSaleOrderRecordResponse(
                value.orderNo(), value.campaignId(), fixedPrice, value.status(), value.createdAt()
        );
    }

    /** 根据指定字段的策略转换金额，未命中策略时保持原值。 */
    private static BigDecimal maskNumber(
            BigDecimal value,
            List<AbacFieldMask> masks,
            String fieldName
    ) {
        for (AbacFieldMask mask : masks == null ? List.<AbacFieldMask>of() : masks) {
            if (!normalize(fieldName).equals(normalize(mask.fieldName()))) {
                continue;
            }
            if ("FULL_MASK".equalsIgnoreCase(mask.maskStrategy())) {
                return null;
            }
            if ("PARTIAL_MASK".equalsIgnoreCase(mask.maskStrategy())) {
                return BigDecimal.ZERO;
            }
        }
        return value;
    }

    /** 兼容数据库下划线字段和 Java 驼峰字段。 */
    private static String normalize(String value) {
        return value == null ? "" : value.replace("_", "").toLowerCase(Locale.ROOT);
    }
}
