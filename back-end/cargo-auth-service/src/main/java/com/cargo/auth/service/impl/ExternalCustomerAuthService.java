package com.cargo.auth.service.impl;

import com.cargo.auth.config.JwtProperties;
import com.cargo.auth.dto.ExternalCustomerLoginRequest;
import com.cargo.auth.dto.ExternalCustomerRegisterRequest;
import com.cargo.auth.dto.ExternalCustomerSessionResponse;
import com.cargo.auth.entity.ExternalCustomerAccount;
import com.cargo.auth.repository.ExternalCustomerAccountRepository;
import com.cargo.auth.service.ExternalCustomerAuthenticationService;
import com.cargo.auth.token.JwtTokenService;
import com.cargo.auth.token.TokenClaims;
import com.cargo.common.exception.BusinessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 外部交易用户认证业务实现
 *
 * 外部账号不创建后台租户成员关系，只签发 actorType=CUSTOMER 的短期访问令牌
 */
@Service
public class ExternalCustomerAuthService implements ExternalCustomerAuthenticationService {
    // 外部用户与后台用户共享 JWT subject 空间，使用固定偏移避免主体 ID 冲突
    public static final long CUSTOMER_ID_OFFSET = 8_000_000_000_000_000_000L;

    private static final String TOKEN_VERSION_KEY_PREFIX = "cargo:auth:token-version:";

    private final ExternalCustomerAccountRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService tokenService;
    private final JwtProperties jwtProperties;
    private final StringRedisTemplate redisTemplate;

    /**
     * 创建外部用户认证服务
     * 注入密码编码、令牌签发和令牌版本缓存依赖
     */
    public ExternalCustomerAuthService(
            ExternalCustomerAccountRepository repository,
            PasswordEncoder passwordEncoder,
            JwtTokenService tokenService,
            JwtProperties jwtProperties,
            StringRedisTemplate redisTemplate
    ) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.jwtProperties = jwtProperties;
        this.redisTemplate = redisTemplate;
    }

    /** 注册独立外部交易账号并直接返回会话 */
    @Transactional
    @Override
    public ExternalCustomerSessionResponse register(ExternalCustomerRegisterRequest request) {
        ExternalCustomerAccount account = new ExternalCustomerAccount(
                null,
                request.username().trim(),
                request.mobile().trim(),
                passwordEncoder.encode(request.password()),
                "ACTIVE",
                0
        );

        // 依赖数据库唯一约束处理并发注册，避免先查后写产生竞态条件
        try {
            repository.create(account);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(
                    "CUSTOMER_ACCOUNT_EXISTS",
                    "用户名或手机号已被注册",
                    HttpStatus.CONFLICT
            );
        }
        return issue(account);
    }

    /** 使用用户名或手机号登录外部交易端 */
    @Override
    public ExternalCustomerSessionResponse login(ExternalCustomerLoginRequest request) {
        ExternalCustomerAccount account = repository.findByLogin(request.account().trim())
                .orElseThrow(this::badCredentials);

        boolean accountIsActive = "ACTIVE".equals(account.getStatus());
        boolean passwordMatches = passwordEncoder.matches(
                request.password(),
                account.getPasswordHash()
        );
        if (!accountIsActive || !passwordMatches) {
            throw badCredentials();
        }
        return issue(account);
    }

    /** 创建外部访问令牌，并使用偏移后的全局主体 ID 避免与后台用户冲突 */
    private ExternalCustomerSessionResponse issue(ExternalCustomerAccount account) {
        long subjectId = CUSTOMER_ID_OFFSET + account.getId();
        TokenClaims claims = new TokenClaims(
                subjectId,
                0,
                account.getUsername(),
                "ACCESS",
                null,
                account.getTokenVersion()
        );
        JwtTokenService.IssuedToken token = tokenService.issue(
                claims,
                jwtProperties.getAccessTokenTtlSeconds(),
                "CUSTOMER"
        );

        // Filter 会比对该版本，缓存缺失或版本不一致时拒绝令牌
        redisTemplate.opsForValue().set(
                TOKEN_VERSION_KEY_PREFIX + subjectId,
                String.valueOf(account.getTokenVersion())
        );
        return new ExternalCustomerSessionResponse(
                account.getId(),
                account.getUsername(),
                token.value(),
                jwtProperties.getAccessTokenTtlSeconds()
        );
    }

    /** 统一外部账号不存在、停用和密码错误 */
    private BusinessException badCredentials() {
        return new BusinessException(
                "UNAUTHENTICATED",
                "账号或密码错误",
                HttpStatus.UNAUTHORIZED
        );
    }
}
