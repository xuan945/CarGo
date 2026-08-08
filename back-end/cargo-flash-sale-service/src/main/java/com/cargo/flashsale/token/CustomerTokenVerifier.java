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

/** 只接受认证服务签发的 CUSTOMER 访问令牌 */
@Component
public class CustomerTokenVerifier {
    private final JwtProperties properties; private final ObjectMapper objectMapper; private final StringRedisTemplate redisTemplate;
    public CustomerTokenVerifier(JwtProperties properties,ObjectMapper objectMapper,StringRedisTemplate redisTemplate){this.properties=properties;this.objectMapper=objectMapper;this.redisTemplate=redisTemplate;}
    public long verify(String header){try{if(header==null||!header.startsWith("Bearer "))throw unauthorized();String[] parts=header.substring(7).trim().split("\\.");if(parts.length!=3)throw unauthorized();String signed=parts[0]+"."+parts[1];if(!MessageDigest.isEqual(sign(signed).getBytes(StandardCharsets.UTF_8),parts[2].getBytes(StandardCharsets.UTF_8)))throw unauthorized();Map<String,Object> claims=objectMapper.readValue(Base64.getUrlDecoder().decode(parts[1]),new TypeReference<>(){});if(!properties.issuer().equals(claims.get("iss"))||!"ACCESS".equals(claims.get("typ"))||!"CUSTOMER".equals(claims.get("actorType"))||((Number)claims.get("exp")).longValue()<=Instant.now().getEpochSecond())throw unauthorized();long id=Long.parseLong((String)claims.get("sub"));AccessTokenVersionValidator.requireCurrent(redisTemplate,id,((Number)claims.get("ver")).longValue());return id;}catch(BusinessException exception){throw exception;}catch(Exception exception){throw unauthorized();}}
    private String sign(String value)throws Exception{Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8),"HmacSHA256"));return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));}
    private BusinessException unauthorized(){return new BusinessException("CUSTOMER_UNAUTHENTICATED","请先登录购买账号",HttpStatus.UNAUTHORIZED);}
}
