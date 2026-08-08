package com.cargo.lead.token;

import com.cargo.common.exception.BusinessException;
import com.cargo.common.token.AccessTokenVersionValidator;
import com.cargo.lead.config.JwtProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** 校验认证服务 HMAC-SHA256 access token，不信任客户端传入的租户。 */
@Component
public class AccessTokenVerifier {
    private final JwtProperties properties;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;

    /** 创建 access token 校验器。 */
    public AccessTokenVerifier(
            JwtProperties properties,
            ObjectMapper objectMapper,
            StringRedisTemplate redisTemplate
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.redisTemplate = redisTemplate;
    }

    /** 校验 Bearer access token 并返回用户租户上下文。 */
    public CurrentUser verify(String header) {
        try {
            if (header == null || !header.startsWith("Bearer ")) {
                throw unauthorized();
            }
            String[] parts = header.substring(7).trim().split("\\.");
            if (parts.length != 3) {
                throw unauthorized();
            }
            String signedContent = parts[0] + "." + parts[1];
            if (!MessageDigest.isEqual(
                    sign(signedContent).getBytes(StandardCharsets.UTF_8),
                    parts[2].getBytes(StandardCharsets.UTF_8)
            )) {
                throw unauthorized();
            }
            Map<String, Object> claims = objectMapper.readValue(
                    Base64.getUrlDecoder().decode(parts[1]),
                    new TypeReference<>() { }
            );
            if (!properties.issuer().equals(claims.get("iss"))
                    || !"ACCESS".equals(claims.get("typ"))
                    || ((Number) claims.get("exp")).longValue() <= Instant.now().getEpochSecond()) {
                throw unauthorized();
            }
            long userId = Long.parseLong((String) claims.get("sub"));
            long tenantId = ((Number) claims.get("tenantId")).longValue();
            long tokenVersion = ((Number) claims.get("ver")).longValue();
            AccessTokenVersionValidator.requireCurrent(redisTemplate, userId, tokenVersion);
            return new CurrentUser(userId, tenantId);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unauthorized();
        }
    }

    private String sign(String value) throws Exception {
        if (properties.secret() == null || properties.secret().length() < 32) {
            throw new IllegalStateException("CARGO_AUTH_JWT_SECRET 必须至少 32 个字符");
        }
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] signature = mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
    }

    private BusinessException unauthorized() {
        return new BusinessException("UNAUTHENTICATED", "未登录或令牌无效", HttpStatus.UNAUTHORIZED);
    }

    public record CurrentUser(long userId, long tenantId) { }
}
