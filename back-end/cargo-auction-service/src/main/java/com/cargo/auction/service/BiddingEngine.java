package com.cargo.auction.service;

import com.cargo.auction.config.AuctionProperties;
import com.cargo.auction.entity.Auction;
import com.cargo.common.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Redis Lua 竞价引擎，原子完成价格、状态、限流、幂等和延时校验。 */
@Component
public class BiddingEngine {
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final AuctionProperties properties;
    private final DefaultRedisScript<String> script;

    public BiddingEngine(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            AuctionProperties properties
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.script = new DefaultRedisScript<>();
        this.script.setLocation(new ClassPathResource("lua/place_bid.lua"));
        this.script.setResultType(String.class);
    }

    public BidDecision place(
            Auction auction,
            long bidderUserId,
            BigDecimal amount,
            String idempotencyKey,
            String bidNo,
        Instant acceptedAt
    ) {
        String stateKey = "auction:{" + auction.getId() + "}:state";
        String idempotencyDigest = sha256(idempotencyKey);
        String idempotencyRedisKey = "auction:{" + auction.getId() + "}:bid:"
                + bidderUserId + ":" + idempotencyDigest;
        String rateKey = "auction:{" + auction.getId() + "}:rate:" + bidderUserId;
        String riskKey = "auction:{" + auction.getId() + "}:risk:blocked:" + bidderUserId;

        String result;
        try {
            initializeState(stateKey, auction);
            result = redisTemplate.execute(
                    script,
                    List.of(stateKey, idempotencyRedisKey, rateKey, riskKey),
                    String.valueOf(acceptedAt.toEpochMilli()),
                    String.valueOf(bidderUserId),
                    String.valueOf(toCents(amount)),
                    bidNo,
                    String.valueOf(properties.bidRateLimitPerSecond()),
                    String.valueOf(properties.idempotencyTtlSeconds())
            );
        } catch (Exception exception) {
            throw new BusinessException(
                    "BIDDING_ENGINE_UNAVAILABLE",
                    "竞价引擎暂时不可用",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
        if (result == null) {
            throw new BusinessException(
                    "BIDDING_ENGINE_UNAVAILABLE",
                    "竞价引擎暂时不可用",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
        return parse(result);
    }

    public void initializeState(String stateKey, Auction auction) {
        Map<String, String> values = Map.of(
                "status", auction.getStatus(),
                "startAt", String.valueOf(auction.getStartAt().toEpochMilli()),
                "endAt", String.valueOf(auction.getEndAt().toEpochMilli()),
                "currentPrice", String.valueOf(toCents(auction.getCurrentPrice())),
                "minIncrement", String.valueOf(toCents(auction.getMinIncrement())),
                "version", String.valueOf(auction.getBidVersion()),
                "extensionThresholdSec", String.valueOf(auction.getExtensionThresholdSec()),
                "extensionSec", String.valueOf(auction.getExtensionSec())
        );
        values.forEach((field, value) -> redisTemplate.opsForHash().putIfAbsent(stateKey, field, value));
    }

    public void replaceState(Auction auction) {
        try {
            String stateKey = "auction:{" + auction.getId() + "}:state";
            redisTemplate.delete(stateKey);
            initializeState(stateKey, auction);
        } catch (Exception exception) {
            throw new BusinessException(
                    "BIDDING_ENGINE_UNAVAILABLE",
                    "竞价引擎暂时不可用",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    private BidDecision parse(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            String code = node.path("code").asText();
            if (!"SUCCESS".equals(code)) {
                throw bidError(code, node.path("minimumAmount").asText(null));
            }
            return new BidDecision(
                    node.path("bidNo").asText(),
                    fromCents(node.path("amount").asLong()),
                    node.path("version").asLong(),
                    Instant.ofEpochMilli(node.path("endAt").asLong()),
                    Instant.ofEpochMilli(node.path("acceptedAt").asLong()),
                    node.path("extended").asBoolean(),
                    node.path("replayed").asBoolean()
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(
                    "BIDDING_ENGINE_INVALID_RESPONSE",
                    "竞价引擎响应无效",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    private BusinessException bidError(String code, String minimumAmount) {
        return switch (code) {
            case "BID_RATE_LIMITED" -> new BusinessException(code, "出价过于频繁", HttpStatus.TOO_MANY_REQUESTS);
            case "BID_TOO_LOW" -> new BusinessException(
                    code,
                    "出价低于最小允许金额：" + fromCents(Long.parseLong(minimumAmount)),
                    HttpStatus.CONFLICT
            );
            case "OUTSIDE_BID_WINDOW" -> new BusinessException(code, "当前不在竞价时间窗口", HttpStatus.CONFLICT);
            case "RISK_BLOCKED" -> new BusinessException(code, "当前账号被风控禁止竞价", HttpStatus.FORBIDDEN);
            default -> new BusinessException("AUCTION_NOT_RUNNING", "拍卖未在进行中", HttpStatus.CONFLICT);
        };
    }

    private long toCents(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2)
                .longValueExact();
    }

    private BigDecimal fromCents(long amount) {
        return BigDecimal.valueOf(amount, 2);
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            throw new IllegalStateException("幂等键摘要生成失败", exception);
        }
    }

    public record BidDecision(
            String bidNo,
            BigDecimal amount,
            long version,
            Instant endAt,
            Instant acceptedAt,
            boolean extended,
            boolean replayed
    ) { }
}
