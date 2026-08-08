package com.cargo.organization.token;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.cargo.organization.config.JwtProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.lang.reflect.Proxy;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class AccessTokenVerifierTest {
    private static final String SECRET = "a-local-test-secret-with-more-than-thirty-two-characters";

    @Test
    void verifiesAccessTokenIssuedByAuthService() throws Exception {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(SECRET);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = (ValueOperations<String, String>) Proxy.newProxyInstance(
                ValueOperations.class.getClassLoader(),
                new Class<?>[]{ValueOperations.class},
                (proxy, method, arguments) -> "get".equals(method.getName()) ? "0" : null
        );
        StringRedisTemplate redisTemplate = new StringRedisTemplate() {
            @Override
            public ValueOperations<String, String> opsForValue() {
                return valueOperations;
            }
        };
        AccessTokenVerifier verifier = new AccessTokenVerifier(
                properties,
                new ObjectMapper(),
                redisTemplate
        );

        String token = createAccessToken();
        CurrentUser currentUser = verifier.verify("Bearer " + token);

        assertEquals(100L, currentUser.userId());
        assertEquals(200L, currentUser.tenantId());
        assertEquals("demo", currentUser.username());
    }

    private String createAccessToken() throws Exception {
        String header = encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        long now = Instant.now().getEpochSecond();
        String payload = encode("""
                {"iss":"cargo-auth-service","sub":"100","tenantId":200,
                "username":"demo","typ":"ACCESS","jti":"test-token","ver":0,"iat":%d,"exp":%d}
                """.formatted(now, now + 60));
        String signedContent = header + "." + payload;
        return signedContent + "." + sign(signedContent);
    }

    private String encode(String value) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private String sign(String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        SecretKeySpec key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        mac.init(key);
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }
}
