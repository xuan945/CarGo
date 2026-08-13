package com.cargo.auth.service.impl;

import com.cargo.auth.entity.UserAccount;
import com.cargo.auth.repository.RefreshSessionRepository;
import com.cargo.auth.repository.UserAccountRepository;
import com.cargo.auth.repository.UserTenantMembershipRepository;
import com.cargo.auth.repository.AuthAuditOutboxRepository;
import com.cargo.auth.service.SessionRevocationService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 用户登录会话批量撤销业务实现
 *
 * 同一事务内撤销 refresh session 并递增数据库令牌版本，
 * 提交后更新 Redis，使所有业务服务立即拒绝旧 access token。
 */
@Service
public class SessionRevocationServiceImpl implements SessionRevocationService {
    private static final String TOKEN_VERSION_KEY_PREFIX = "cargo:auth:token-version:";
    private final UserAccountRepository userAccountRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final StringRedisTemplate redisTemplate;
    private final AuthAuditOutboxRepository auditOutboxRepository;
    private final UserTenantMembershipRepository membershipRepository;

    /**
     * 创建会话撤销业务服务
     */
    public SessionRevocationServiceImpl(
            UserAccountRepository userAccountRepository,
            RefreshSessionRepository refreshSessionRepository,
            StringRedisTemplate redisTemplate,
            AuthAuditOutboxRepository auditOutboxRepository,
            UserTenantMembershipRepository membershipRepository
    ) {
        this.userAccountRepository = userAccountRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.redisTemplate = redisTemplate;
        this.auditOutboxRepository = auditOutboxRepository;
        this.membershipRepository = membershipRepository;
    }

    /**
     * 幂等撤销指定用户的 refresh session 和旧 access token
     */
    @Override
    @Transactional
    public void revokeUsers(List<Long> userIds) {
        // 去重
        Set<Long> uniqueUserIds = userIds == null ? Set.of() : Set.copyOf(userIds);
        Map<Long, Long> committedVersions = new HashMap<>();

        // 循环失效 refresh token
        for (Long userId : uniqueUserIds) {
            // 账户 version+1 用于让 access token 立即失效
            if (userAccountRepository.increaseTokenVersion(userId) != 1) {
                continue;
            }
            // 撤销用户所有 refresh token
            refreshSessionRepository.revokeAllByUserId(userId);
            // 获取并暂存用户 account 现有 version
            UserAccount account = userAccountRepository.findById(userId).orElseThrow();
            committedVersions.put(userId, account.getTokenVersion());
            auditOutboxRepository.create(
                    UUID.randomUUID().toString(),
                    membershipRepository.findDefaultTenantId(account.getId()).orElse(0L),
                    null,
                    "SESSIONS_REVOKED", "USER_ACCOUNT", String.valueOf(userId), null, "SUCCESS"
            );
        }

        // 事务提交后回调修改 Redis 中的 token version
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                committedVersions.forEach((userId, version) -> redisTemplate.opsForValue().set(
                        TOKEN_VERSION_KEY_PREFIX + userId,
                        String.valueOf(version)
                ));
            }
        });
    }
}
