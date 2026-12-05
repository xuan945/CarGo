package com.cargo.flashsale.token;

import com.cargo.common.exception.BusinessException;
import com.cargo.common.token.AccessTokenVersionValidator;
import com.cargo.flashsale.config.JwtProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 秒杀消费者访问令牌校验器
 *
 * 只接受认证服务签发的 CUSTOMER access token，并校验 Redis 中的令牌版本。
 */
@Component
public class CustomerTokenVerifier {
    private final JwtProperties properties;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;

    /**
     * 创建消费者令牌校验器
     */
    public CustomerTokenVerifier(
            JwtProperties properties,
            ObjectMapper objectMapper,
            StringRedisTemplate redisTemplate
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.redisTemplate = redisTemplate;
    }

    /**
     * 校验消费者 JWT 并返回消费者身份
     */
    public CurrentCustomer verifyPrincipal(String header) {
        try {
            if (header == null || !header.startsWith("Bearer ")) {
                throw unauthorized();
            }
            String[] parts = header.substring(7).trim().split("\\.");
            if (parts.length != 3) {
                throw unauthorized();
            }
            String signedContent = parts[0] + "." + parts[1];
            boolean signatureMatches = MessageDigest.isEqual(
                    sign(signedContent).getBytes(StandardCharsets.UTF_8),
                    parts[2].getBytes(StandardCharsets.UTF_8)
            );
            if (!signatureMatches) {
                throw unauthorized();
            }
            Map<String, Object> claims = objectMapper.readValue(
                    Base64.getUrlDecoder().decode(parts[1]),
                    new TypeReference<>() { }
            );
            boolean validClaims = properties.issuer().equals(claims.get("iss"))
                    && "ACCESS".equals(claims.get("typ"))
                    && "CUSTOMER".equals(claims.get("actorType"))
                    && ((Number) claims.get("exp")).longValue() > Instant.now().getEpochSecond();
            if (!validClaims) {
                throw unauthorized();
            }
            long userId = Long.parseLong((String) claims.get("sub"));
            long tokenVersion = ((Number) claims.get("ver")).longValue();
            AccessTokenVersionValidator.requireCurrent(redisTemplate, userId, tokenVersion);
            return new CurrentCustomer(userId);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unauthorized();
        }
    }

    /**
     * 计算 JWT 内容的 HMAC-SHA256 签名
     */
    private String sign(String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * 创建消费者未认证错误
     */
    private BusinessException unauthorized() {
        return new BusinessException(
                "CUSTOMER_UNAUTHENTICATED",
                "请先登录购买账号",
                HttpStatus.UNAUTHORIZED
        );
    }

    /**
     * Filter 写入请求上下文的消费者身份
     */
    public record CurrentCustomer(long userId) { }
}
