package com.cargo.permission.token;

import com.cargo.common.exception.BusinessException;
import com.cargo.common.token.AccessTokenVersionValidator;
import com.cargo.permission.config.JwtProperties;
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

/**
 * 权限服务 access token 校验组件。
 *
 * 校验认证服务签发的 HMAC-SHA256 JWT，并输出不可由客户端伪造的用户与租户上下文。
 */
@Component
public class AccessTokenVerifier {
    private final JwtProperties jwtProperties;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;

    public AccessTokenVerifier(
            JwtProperties jwtProperties,
            ObjectMapper objectMapper,
            StringRedisTemplate redisTemplate
    ) {
        this.jwtProperties = jwtProperties;
        this.objectMapper = objectMapper;
        this.redisTemplate = redisTemplate;
    }

    public CurrentUser verify(String authorizationHeader) {
        String token = extractBearerToken(authorizationHeader);
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                throw unauthenticated();
            }
            String signedContent = parts[0] + "." + parts[1];
            byte[] expectedSignature = sign(signedContent).getBytes(StandardCharsets.UTF_8);
            byte[] suppliedSignature = parts[2].getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(expectedSignature, suppliedSignature)) {
                throw unauthenticated();
            }
            String payloadJson = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            Map<String, Object> payload = objectMapper.readValue(payloadJson, new TypeReference<>() { });
            boolean issuerMatches = jwtProperties.getIssuer().equals(payload.get("iss"));
            boolean isAccessToken = "ACCESS".equals(payload.get("typ"));
            boolean isExpired = ((Number) payload.get("exp")).longValue() <= Instant.now().getEpochSecond();
            if (!issuerMatches || !isAccessToken || isExpired) {
                throw unauthenticated();
            }
            long userId = Long.parseLong((String) payload.get("sub"));
            long tenantId = ((Number) payload.get("tenantId")).longValue();
            long tokenVersion = ((Number) payload.get("ver")).longValue();
            AccessTokenVersionValidator.requireCurrent(redisTemplate, userId, tokenVersion);
            return new CurrentUser(userId, tenantId, (String) payload.get("username"));
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unauthenticated();
        }
    }

    private String extractBearerToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw unauthenticated();
        }
        String token = authorizationHeader.substring("Bearer ".length()).trim();
        if (token.isEmpty()) {
            throw unauthenticated();
        }
        return token;
    }

    private String sign(String value) throws Exception {
        String secret = jwtProperties.getSecret();
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("CARGO_AUTH_JWT_SECRET必须至少32字符");
        }
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }

    private BusinessException unauthenticated() {
        return new BusinessException("UNAUTHENTICATED", "未登录或令牌无效", HttpStatus.UNAUTHORIZED);
    }
}
