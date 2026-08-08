package com.cargo.organization.token;

import com.cargo.common.exception.BusinessException;
import com.cargo.common.token.AccessTokenVersionValidator;
import com.cargo.organization.config.JwtProperties;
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
 * access token 校验组件。
 *
 * 验证认证服务签发的 HMAC-SHA256 JWT，提取用户和租户信息。
 * 本组件只确认身份真实性；组织级角色权限由后续权限服务负责。
 */
@Component
public class AccessTokenVerifier {
    private final JwtProperties jwtProperties;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;

    /**
     * 创建令牌校验器。
     * Spring 注入共享 JWT 配置和 JSON 解析器。
     */
    public AccessTokenVerifier(
            JwtProperties jwtProperties,
            ObjectMapper objectMapper,
            StringRedisTemplate redisTemplate
    ) {
        this.jwtProperties = jwtProperties;
        this.objectMapper = objectMapper;
        this.redisTemplate = redisTemplate;
    }

    /**
     * 校验 Bearer access token。
     * 验证签名、签发者、类型和过期时间后返回当前用户。
     */
    public CurrentUser verify(String authorizationHeader) {
        // 从标准 Authorization 请求头中提取原始 JWT
        String token = extractBearerToken(authorizationHeader);

        try {
            // JWT 必须严格由 header、payload、signature 三段组成
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                throw unauthenticated();
            }

            // 重新计算签名，并以常量时间比较避免时序泄露
            String signedContent = parts[0] + "." + parts[1];
            byte[] expectedSignature = sign(signedContent).getBytes(StandardCharsets.UTF_8);
            byte[] suppliedSignature = parts[2].getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(expectedSignature, suppliedSignature)) {
                throw unauthenticated();
            }

            // payload 仅编码未加密，解码后读取认证服务写入的声明
            String payloadJson = new String(
                    Base64.getUrlDecoder().decode(parts[1]),
                    StandardCharsets.UTF_8
            );
            Map<String, Object> payload = objectMapper.readValue(payloadJson, new TypeReference<>() { });

            // 组织服务只接受认证服务签发且类型为 ACCESS 的未过期令牌
            boolean issuerMatches = jwtProperties.getIssuer().equals(payload.get("iss"));
            boolean isAccessToken = "ACCESS".equals(payload.get("typ"));
            boolean isExpired = ((Number) payload.get("exp")).longValue() <= Instant.now().getEpochSecond();
            if (!issuerMatches || !isAccessToken || isExpired) {
                throw unauthenticated();
            }

            // 将通过校验的 claim 转换为当前请求的用户和租户数据
            long userId = Long.parseLong((String) payload.get("sub"));
            long tenantId = ((Number) payload.get("tenantId")).longValue();
            long tokenVersion = ((Number) payload.get("ver")).longValue();
            // 校验 Redis 中存储的 version 与当前 token 的 version 是否一致（用于即时下线用户）
            AccessTokenVersionValidator.requireCurrent(redisTemplate, userId, tokenVersion);
            String username = (String) payload.get("username");
            return new CurrentUser(userId, tenantId, username);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unauthenticated();
        }
    }

    /**
     * 提取 Authorization 请求头中的 JWT。
     * 仅接受 Bearer 认证方案。
     */
    private String extractBearerToken(String authorizationHeader) {
        // 拒绝缺少请求头或使用其他认证方案的请求
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw unauthenticated();
        }

        String token = authorizationHeader.substring("Bearer ".length()).trim();
        if (token.isEmpty()) {
            throw unauthenticated();
        }
        return token;
    }

    /**
     * 计算 JWT 内容的 HMAC-SHA256 签名。
     * 使用与认证服务相同的环境变量密钥。
     */
    private String sign(String value) throws Exception {
        // 共享密钥必须来自部署环境，禁止使用过短或硬编码的值
        String secret = jwtProperties.getSecret();
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("CARGO_AUTH_JWT_SECRET必须至少32字符");
        }

        Mac mac = Mac.getInstance("HmacSHA256");
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        mac.init(key);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                mac.doFinal(value.getBytes(StandardCharsets.UTF_8))
        );
    }

    /**
     * 创建统一未认证异常。
     * 避免暴露令牌结构或签名失败的具体原因。
     */
    private BusinessException unauthenticated() {
        return new BusinessException(
                "UNAUTHENTICATED",
                "未登录或令牌无效",
                HttpStatus.UNAUTHORIZED
        );
    }
}
