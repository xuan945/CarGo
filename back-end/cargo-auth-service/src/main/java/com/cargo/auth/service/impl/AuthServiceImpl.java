package com.cargo.auth.service.impl;

import com.cargo.auth.config.JwtProperties;
import com.cargo.auth.client.PermissionIdentityClient;
import com.cargo.auth.dto.AuthUser;
import com.cargo.auth.dto.LoginRequest;
import com.cargo.auth.dto.LoginResponse;
import com.cargo.auth.dto.RefreshTokenRequest;
import com.cargo.auth.dto.SwitchTenantRequest;
import com.cargo.auth.entity.RefreshSession;
import com.cargo.auth.entity.UserAccount;
import com.cargo.auth.repository.RefreshSessionRepository;
import com.cargo.auth.repository.UserAccountRepository;
import com.cargo.auth.repository.UserTenantMembershipRepository;
import com.cargo.auth.repository.AuthAuditOutboxRepository;
import com.cargo.auth.service.AuthService;
import com.cargo.auth.token.JwtTokenService;
import com.cargo.auth.token.TokenClaims;
import com.cargo.common.exception.BusinessException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 认证用例服务实现。
 *
 * 实现账号密码登录和 refresh token 刷新两个认证流程，协调账号仓储、会话仓储、
 * BCrypt 密码编码器和 JWT 组件。Controller 只调用本类，不直接访问数据库。
 *
 * 安全规则：账号不存在、账号非 ACTIVE、密码错误均返回相同的未认证错误，避免枚举账号；
 * refresh 流程必须先通过 JWT 签名校验，再检查服务端会话，随后撤销旧会话并签发新令牌，
 * 使每个 refresh token 只能使用一次。
 */
@Service
public class AuthServiceImpl implements AuthService {
    private static final String TOKEN_VERSION_KEY_PREFIX = "cargo:auth:token-version:";
    /** JWT 中表示“已认证但尚无租户上下文”的保留值，不对应任何真实租户。 */
    private static final long UNSCOPED_TENANT_ID = 0L;
    private final UserAccountRepository userRepository;
    private final RefreshSessionRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService tokenService;
    private final JwtProperties jwtProperties;
    private final StringRedisTemplate redisTemplate;
    private final AuthAuditOutboxRepository auditOutboxRepository;
    private final PermissionIdentityClient permissionIdentityClient;
    private final UserTenantMembershipRepository membershipRepository;

    /**
     * 创建认证业务服务。
     * Spring 注入账号、会话、密码、JWT 和注册配置依赖。
     */
    public AuthServiceImpl(
            UserAccountRepository userRepository,
            RefreshSessionRepository sessionRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService tokenService,
            JwtProperties jwtProperties,
            StringRedisTemplate redisTemplate,
            AuthAuditOutboxRepository auditOutboxRepository,
            PermissionIdentityClient permissionIdentityClient,
            UserTenantMembershipRepository membershipRepository
    ) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.jwtProperties = jwtProperties;
        this.redisTemplate = redisTemplate;
        this.auditOutboxRepository = auditOutboxRepository;
        this.permissionIdentityClient = permissionIdentityClient;
        this.membershipRepository = membershipRepository;
    }


    /**
     * 校验账号和密码并登录。
     * 认证成功后签发登录令牌。
     */
    @Override
    @Transactional
    public LoginResponse login(LoginRequest request) {
        // 先查账号再验证 BCrypt；不可用账号也复用相同错误消息，避免账号探测
        UserAccount user = userRepository.findByAccount(request.account().trim())
                .orElseThrow(this::badCredentials);
        boolean accountIsActive = "ACTIVE".equals(user.getStatus());
        boolean passwordMatches = passwordEncoder.matches(request.password(), user.getPasswordHash());
        if (!accountIsActive || !passwordMatches) {
            throw badCredentials();
        }

        // 登录成功后统一创建 access token、refresh token 和服务端会话
        long tenantId = membershipRepository.findDefaultTenantId(user.getId()).orElse(UNSCOPED_TENANT_ID);
        LoginResponse response = issueTokens(user, tenantId);
        recordAudit(user, tenantId, "LOGIN");
        return response;
    }

    @Override
    @Transactional
    /**
     * 使用 refresh token 续期登录状态。
     * 撤销旧会话后签发新的令牌对。
     */
    public LoginResponse refresh(RefreshTokenRequest request) {
        // 先验证 JWT 签名、签发者、类型和有效期
        TokenClaims claims = tokenService.verifyRefreshToken(request.refreshToken());
        // JWT 有效不等于会话有效：管理员撤销或上一次刷新后，数据库会话会阻断重放
        RefreshSession session = sessionRepository.findActiveByTokenId(claims.tokenId(), Instant.now())
                .orElseThrow(this::badRefreshToken);
        // 在同一事务内先撤销旧会话，确保 refresh token 只能成功使用一次
        sessionRepository.revoke(session.getId());
        // 重新读取账号状态，确保停用账号不能继续刷新令牌
        UserAccount user = userRepository.findById(claims.userId()).orElseThrow(this::badRefreshToken);
        if (!"ACTIVE".equals(user.getStatus())) {
            throw badRefreshToken();
        }
        if (claims.tokenVersion() != user.getTokenVersion()) {
            throw badRefreshToken();
        }
        boolean unscopedAccount = claims.tenantId() == UNSCOPED_TENANT_ID
                && membershipRepository.countActiveMemberships(user.getId()) == 0;
        if (!unscopedAccount && membershipRepository.countActive(user.getId(), claims.tenantId()) == 0) {
            throw badRefreshToken();
        }
        LoginResponse response = issueTokens(user, claims.tenantId());
        recordAudit(user, claims.tenantId(), "TOKEN_REFRESH");
        return response;
    }

    /** 在认证事务内写入统一审计 Outbox，不记录账号、密码或令牌内容。 */
    private void recordAudit(UserAccount user, long tenantId, String action) {
        auditOutboxRepository.create(
                UUID.randomUUID().toString(), tenantId, user.getId(), action,
                "USER_ACCOUNT", String.valueOf(user.getId()), null, "SUCCESS"
        );
    }

    /**
     * 为已认证账号创建令牌对。
     * access token 仅返回客户端，refresh token 同时创建服务端会话。
     */
    /** 使用 refresh token 切换到用户已经加入的目标租户 */
    @Override
    @Transactional
    public LoginResponse switchTenant(SwitchTenantRequest request) {
        TokenClaims claims = tokenService.verifyRefreshToken(request.refreshToken());
        RefreshSession session = sessionRepository.findActiveByTokenId(claims.tokenId(), Instant.now())
                .orElseThrow(this::badRefreshToken);
        UserAccount user = userRepository.findById(claims.userId()).orElseThrow(this::badRefreshToken);
        if (!"ACTIVE".equals(user.getStatus()) || claims.tokenVersion() != user.getTokenVersion()) {
            throw badRefreshToken();
        }
        if (membershipRepository.countActive(user.getId(), request.tenantId()) == 0) {
            throw new BusinessException("TENANT_ACCESS_DENIED", "用户未加入目标租户", HttpStatus.FORBIDDEN);
        }
        sessionRepository.revoke(session.getId());
        membershipRepository.setDefault(user.getId(), request.tenantId());
        LoginResponse response = issueTokens(user, request.tenantId());
        recordAudit(user, request.tenantId(), "TENANT_SWITCH");
        return response;
    }

    private LoginResponse issueTokens(UserAccount user, long tenantId) {
        // access token 无需入库，短期有效；refresh token 的 jti 必须入库以支持主动撤销和轮换
        TokenClaims accessClaims = new TokenClaims(
                user.getId(),
                tenantId,
                user.getUsername(),
                "ACCESS",
                null,
                user.getTokenVersion()
        );
        JwtTokenService.IssuedToken access = tokenService.issue(accessClaims, jwtProperties.getAccessTokenTtlSeconds());
        TokenClaims refreshClaims = new TokenClaims(
                user.getId(),
                tenantId,
                user.getUsername(),
                "REFRESH",
                null,
                user.getTokenVersion()
        );
        JwtTokenService.IssuedToken refresh = tokenService.issue(
                refreshClaims,
                jwtProperties.getRefreshTokenTtlSeconds()
        );

        // 仅保存 refresh token 的 jti，用于撤销和一次性轮换
        RefreshSession session = new RefreshSession(
                java.util.UUID.randomUUID().toString(),
                user.getId(),
                refresh.tokenId(),
                refresh.expiresAt()
        );
        sessionRepository.create(session);

        // Redis 保存当前令牌版本，业务服务据此即时拒绝被撤销的 access token
        redisTemplate.opsForValue().set(
                TOKEN_VERSION_KEY_PREFIX + user.getId(),
                String.valueOf(user.getTokenVersion())
        );

        // 响应只携带安全的用户摘要，不暴露密码哈希
        PermissionIdentityClient.Identity identity = tenantId == UNSCOPED_TENANT_ID
                ? new PermissionIdentityClient.Identity(false, false)
                : permissionIdentityClient.resolve(user.getId(), tenantId);
        AuthUser authUser = new AuthUser(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                tenantId == UNSCOPED_TENANT_ID ? null : tenantId,
                user.getStatus(),
                identity.platformSuperAdmin(),
                identity.tenantSuperAdmin(),
                membershipRepository.findActiveTenantIds(user.getId()),
                membershipRepository.findActiveTenants(user.getId())
        );
        return new LoginResponse(
                access.value(),
                refresh.value(),
                jwtProperties.getAccessTokenTtlSeconds(),
                authUser
        );
    }
    /**
     * 创建登录失败异常。
     * 统一账号不存在、密码错误和账号不可用时的返回信息。
     */
    private BusinessException badCredentials() {
        return new BusinessException(
                "UNAUTHENTICATED",
                "账号或密码错误",
                HttpStatus.UNAUTHORIZED
        );
    }

    /**
     * 创建刷新令牌失败异常。
     * 不区分签名失效、已过期或已撤销，避免泄露会话状态。
     */
    private BusinessException badRefreshToken() {
        return new BusinessException(
                "UNAUTHENTICATED",
                "刷新令牌无效或已失效",
                HttpStatus.UNAUTHORIZED
        );
    }

}
