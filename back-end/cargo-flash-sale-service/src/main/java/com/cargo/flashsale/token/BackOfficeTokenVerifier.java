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
 * 后台用户访问令牌校验器
 *
 * 仅接受认证服务签发的非 CUSTOMER access token，并提取权限中心所需的用户与租户上下文
 */
@Component
public class BackOfficeTokenVerifier {
    private final JwtProperties properties;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;

    /** 创建后台令牌校验器。 */
    public BackOfficeTokenVerifier(JwtProperties properties, ObjectMapper objectMapper, StringRedisTemplate redisTemplate) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.redisTemplate = redisTemplate;
    }

    /** 校验令牌并返回后台用户上下文。 */
    public CurrentUser verify(String header) {
        try {
            if (header == null || !header.startsWith("Bearer ")) {
                throw unauthorized();
            }
            String[] parts = header.substring(7).trim().split("\\.");
            if (parts.length != 3) {
                throw unauthorized();
            }
            String signed = parts[0] + "." + parts[1];
            if (!MessageDigest.isEqual(sign(signed).getBytes(StandardCharsets.UTF_8), parts[2].getBytes(StandardCharsets.UTF_8))) {
                throw unauthorized();
            }
            Map<String, Object> claims = objectMapper.readValue(Base64.getUrlDecoder().decode(parts[1]), new TypeReference<>() { });
            boolean valid = properties.issuer().equals(claims.get("iss"))
                    && "ACCESS".equals(claims.get("typ"))
                    && !"CUSTOMER".equals(claims.get("actorType"))
                    && ((Number) claims.get("exp")).longValue() > Instant.now().getEpochSecond();
            if (!valid) {
                throw unauthorized();
            }
            long userId = Long.parseLong((String) claims.get("sub"));
            long tenantId = ((Number) claims.get("tenantId")).longValue();
            AccessTokenVersionValidator.requireCurrent(redisTemplate, userId, ((Number) claims.get("ver")).longValue());
            return new CurrentUser(userId, tenantId);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unauthorized();
        }
    }

    /** 使用共享密钥验证 JWT 签名。 */
    private String sign(String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }

    /** 返回不泄露令牌细节的认证失败异常。 */
    private BusinessException unauthorized() {
        return new BusinessException("UNAUTHENTICATED", "未登录或令牌无效", HttpStatus.UNAUTHORIZED);
    }

    /** 后台权限调用所需的身份边界。 */
    public record CurrentUser(long userId, long tenantId) { }
}
