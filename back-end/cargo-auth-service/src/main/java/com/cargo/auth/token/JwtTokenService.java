package com.cargo.auth.token;

import com.cargo.auth.config.JwtProperties;
import com.cargo.common.exception.BusinessException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
/**
 * 基于 JDK HMAC-SHA256 的轻量 JWT 签发与校验组件。
 *
 * 该组件只负责令牌完整性、签发者、类型和过期时间；refresh token 是否仍然可用由
 * user_refresh_session 表负责。两者结合才能抵抗令牌重放与账号停用后继续访问。
 */
public class JwtTokenService {
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private final JwtProperties properties;
    private final ObjectMapper objectMapper;
    public JwtTokenService(JwtProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * 签发 JWT
     */
    public IssuedToken issue(TokenClaims claims, long ttlSeconds) {
        return issue(claims,ttlSeconds,"INTERNAL");
    }

    /** 为独立外部交易账号签发带主体类型的访问令牌 */
    public IssuedToken issue(TokenClaims claims,long ttlSeconds,String actorType) {
        Instant expiresAt = Instant.now().plusSeconds(ttlSeconds);
        String tokenId = UUID.randomUUID().toString();
        // 使用显式 payload 字段，令牌格式稳定，便于网关和其他服务按约定解析
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("iss", properties.getIssuer());
        body.put("sub", String.valueOf(claims.userId()));
        body.put("tenantId", claims.tenantId());
        body.put("username", claims.username());
        body.put("typ", claims.type());
        body.put("jti", tokenId);
        body.put("ver", claims.tokenVersion());
        body.put("actorType", actorType);
        body.put("iat", Instant.now().getEpochSecond());
        body.put("exp", expiresAt.getEpochSecond());
        try {
            String header = encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
            String payload = encode(objectMapper.writeValueAsString(body));
            // JWT 的签名覆盖 header 和 payload；不得仅对 payload 签名
            String signed = header + "." + payload;
            return new IssuedToken(signed + "." + sign(signed), tokenId, expiresAt);
        } catch (Exception exception) {
            throw new IllegalStateException("JWT签发失败", exception);
        }
    }

    public TokenClaims verifyRefreshToken(String token) {
        try {
            String[] parts = token.split("\\.");
            // MessageDigest.isEqual 避免普通字符串比较在签名首个不同字符处提前返回
            if (parts.length != 3) {
                invalid();
            }

            // 校验签名
            String signedContent = parts[0] + "." + parts[1];
            byte[] expectedSignature = sign(signedContent).getBytes(StandardCharsets.UTF_8);
            byte[] suppliedSignature = parts[2].getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(expectedSignature, suppliedSignature)) {
                invalid();
            }

            // 反序列化 body
            String payloadJson = new String(
                    Base64.getUrlDecoder().decode(parts[1]),
                    StandardCharsets.UTF_8
            );
            Map<String, Object> body = objectMapper.readValue(payloadJson, new TypeReference<>() {});
            // 仅 refresh token 可调用刷新接口，access token 即使签名有效也必须拒绝
            boolean issuerMatches = properties.getIssuer().equals(body.get("iss"));
            boolean isRefreshToken = "REFRESH".equals(body.get("typ"));
            boolean isExpired = ((Number) body.get("exp")).longValue() <= Instant.now().getEpochSecond();
            if (!issuerMatches || !isRefreshToken || isExpired) {
                invalid();
            }

            return new TokenClaims(
                    Long.parseLong((String) body.get("sub")),
                    ((Number) body.get("tenantId")).longValue(),
                    (String) body.get("username"),
                    (String) body.get("typ"),
                    (String) body.get("jti"),
                    ((Number) body.get("ver")).longValue()
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unauthorized();
        }
    }
    private String encode(String value) {
        return ENCODER.encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
    private String sign(String value) throws Exception {
        // 禁止回退到硬编码开发密钥，生产环境必须在部署平台注入随机密钥
        if (properties.getSecret() == null || properties.getSecret().length() < 32) {
            throw new IllegalStateException("CARGO_AUTH_JWT_SECRET必须至少32字符");
        }
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(properties.getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return ENCODER.encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }
    private void invalid() {
        throw unauthorized();
    }

    private BusinessException unauthorized() {
        return new BusinessException(
                "UNAUTHENTICATED",
                "令牌无效或已过期",
                HttpStatus.UNAUTHORIZED
        );
    }
    public record IssuedToken(
            String value,
            String tokenId,
            Instant expiresAt
    ) { }
}
