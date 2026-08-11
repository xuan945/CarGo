package com.cargo.auction.service;

import com.cargo.auction.dto.AbacFieldMask;
import com.cargo.auction.dto.AuctionResponse;
import java.math.BigDecimal;
import java.util.List;

/** 将 ABAC 列级策略应用至拍卖管理端响应。 */
public final class AuctionAbacResponseMapper {
    private AuctionAbacResponseMapper() { }

    public static AuctionResponse mask(AuctionResponse value, List<AbacFieldMask> masks) {
        String auctionNo = value.auctionNo();
        BigDecimal reservePrice = value.reservePrice();
        BigDecimal currentPrice = value.currentPrice();
        for (AbacFieldMask mask : masks == null ? List.<AbacFieldMask>of() : masks) {
            String field = normalize(mask.fieldName());
            if ("auctionno".equals(field) && masked(mask.maskStrategy())) auctionNo = text(auctionNo, mask.maskStrategy());
            if ("reserveprice".equals(field) && masked(mask.maskStrategy())) reservePrice = number(mask.maskStrategy());
            if ("currentprice".equals(field) && masked(mask.maskStrategy())) currentPrice = number(mask.maskStrategy());
        }
        return new AuctionResponse(value.id(), auctionNo, value.preOwnedVehicleId(), value.organizationId(),
                value.auctionType(), value.startingPrice(), reservePrice, value.minIncrement(), currentPrice,
                value.startAt(), value.endAt(), value.extensionThresholdSeconds(), value.extensionSeconds(),
                value.status(), value.bidVersion(), value.version(), value.leading());
    }

    private static boolean masked(String strategy) {
        return "FULL_MASK".equalsIgnoreCase(strategy) || "PARTIAL_MASK".equalsIgnoreCase(strategy);
    }

    private static String text(String value, String strategy) {
        if (value == null || "FULL_MASK".equalsIgnoreCase(strategy) || value.length() < 3) return "******";
        int keep = Math.max(1, (int) Math.floor(value.length() * .15));
        return value.substring(0, keep) + "******" + value.substring(value.length() - keep);
    }

    private static BigDecimal number(String strategy) {
        return "PARTIAL_MASK".equalsIgnoreCase(strategy) ? BigDecimal.ZERO : null;
    }

    private static String normalize(String fieldName) {
        return fieldName == null ? "" : fieldName.replace("_", "").toLowerCase(java.util.Locale.ROOT);
    }
}
