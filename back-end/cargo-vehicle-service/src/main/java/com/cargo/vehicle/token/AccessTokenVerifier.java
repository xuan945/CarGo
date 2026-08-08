package com.cargo.vehicle.token;

import com.cargo.common.exception.BusinessException;
import com.cargo.common.token.AccessTokenVersionValidator;
import com.cargo.vehicle.config.JwtProperties;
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
 * 车辆服务 access token 校验组件
 *
 * 校验认证服务 JWT 的签名、有效期和 Redis 撤销版本，
 * 不信任客户端自行提交的用户或租户标识。
 */
@Component
public class AccessTokenVerifier {
    private final JwtProperties properties;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;

    /**
     * 创建车辆服务令牌校验器
     */
    public AccessTokenVerifier(
            JwtProperties properties,
            ObjectMapper objectMapper,
            StringRedisTemplate redisTemplate
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.redisTemplate = redisTemplate;
    }

    /**
     * 验证 Bearer access token 并提取用户租户上下文
     */
    public CurrentUser verify(String authorizationHeader) {
        try {
            if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
                throw unauthorized();
            }
            String[] parts = authorizationHeader.substring(7).trim().split("\\.");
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
                    && ((Number) claims.get("exp")).longValue() > Instant.now().getEpochSecond();
            if (!validClaims) {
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

    /**
     * 计算 JWT 内容的 HMAC-SHA256 签名
     */
    private String sign(String value) throws Exception {
        if (properties.secret() == null || properties.secret().length() < 32) {
            throw new IllegalStateException("CARGO_AUTH_JWT_SECRET 必须至少 32 个字符");
        }
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * 创建统一未认证异常
     */
    private BusinessException unauthorized() {
        return new BusinessException("UNAUTHENTICATED", "未登录或令牌无效", HttpStatus.UNAUTHORIZED);
    }
}
