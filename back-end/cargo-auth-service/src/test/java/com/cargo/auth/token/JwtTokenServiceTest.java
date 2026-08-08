package com.cargo.auth.token;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.cargo.auth.config.JwtProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class JwtTokenServiceTest {
    @Test
    void issuesAndVerifiesARefreshToken() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("a-local-test-secret-with-more-than-thirty-two-characters");
        JwtTokenService service = new JwtTokenService(properties, new ObjectMapper());

        JwtTokenService.IssuedToken issued = service.issue(
                new TokenClaims(100L, 200L, "demo", "REFRESH", null, 0L),
                60
        );
        TokenClaims claims = service.verifyRefreshToken(issued.value());

        assertEquals(100L, claims.userId());
        assertEquals(200L, claims.tenantId());
        assertEquals("demo", claims.username());
        assertEquals("REFRESH", claims.type());
        assertEquals(issued.tokenId(), claims.tokenId());
    }
}
