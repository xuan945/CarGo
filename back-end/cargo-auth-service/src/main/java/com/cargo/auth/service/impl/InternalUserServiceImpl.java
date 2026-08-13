package com.cargo.auth.service.impl;

import com.cargo.auth.dto.CreateTenantUserRequest;
import com.cargo.auth.dto.CreatedTenantUserResponse;
import com.cargo.auth.dto.InternalTenantUserResponse;
import com.cargo.auth.dto.InternalUserExistenceResponse;
import com.cargo.auth.dto.InternalUserStatusResponse;
import com.cargo.auth.entity.UserAccount;
import com.cargo.auth.repository.UserAccountRepository;
import com.cargo.auth.repository.UserTenantMembershipRepository;
import com.cargo.auth.service.InternalUserService;
import com.cargo.common.exception.BusinessException;
import java.util.List;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 认证服务受信账号业务实现
 *
 * 账号不保存默认租户，租户归属仅通过用户租户成员关系表达。
 * 本类不处理内部服务令牌，服务身份认证由 Controller 边界完成。
 */
@Service
public class InternalUserServiceImpl implements InternalUserService {
    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserTenantMembershipRepository membershipRepository;

    /**
     * 创建受信账号业务服务
     */
    public InternalUserServiceImpl(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder,
            UserTenantMembershipRepository membershipRepository
    ) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.membershipRepository = membershipRepository;
    }

    /**
     * 创建普通平台账号并按需加入指定租户
     */
    @Override
    @Transactional
    public CreatedTenantUserResponse createUser(CreateTenantUserRequest request) {
        String username = request.username().trim();
        if (userAccountRepository.findByAccount(username).isPresent()) {
            throw usernameExists();
        }

        UserAccount account = new UserAccount(
                0L,
                username,
                request.fullName().trim(),
                passwordEncoder.encode(request.password()),
                "ACTIVE",
                0L
        );
        try {
            userAccountRepository.create(account);
        } catch (DuplicateKeyException exception) {
            // 数据库唯一约束作为并发创建时的最终保护
            throw usernameExists();
        }

        UserAccount savedAccount = userAccountRepository.findByAccount(username)
                .orElseThrow(() -> new IllegalStateException("用户保存后无法读取"));
        if (request.tenantId() != null) {
            membershipRepository.add(savedAccount.getId(), request.tenantId(), false);
        }
        return new CreatedTenantUserResponse(
                savedAccount.getId(),
                request.tenantId(),
                savedAccount.getUsername(),
                savedAccount.getFullName()
        );
    }

    /**
     * 将启用的平台账号加入指定租户
     */
    @Override
    public void addUserToTenant(long userId, long tenantId) {
        UserAccount account = userAccountRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(
                        "USER_NOT_FOUND",
                        "用户不存在",
                        HttpStatus.NOT_FOUND
                ));
        if (!"ACTIVE".equals(account.getStatus())) {
            throw new BusinessException(
                    "USER_NOT_AVAILABLE",
                    "用户账号不可用",
                    HttpStatus.UNPROCESSABLE_ENTITY
            );
        }
        membershipRepository.add(userId, tenantId, false);
    }

    /**
     * 查询租户内的启用账号摘要
     */
    @Override
    public List<InternalTenantUserResponse> getTenantUsers(long tenantId, String keyword, int limit) {
        String normalizedKeyword = keyword == null ? null : keyword.trim();
        int safeLimit = Math.min(Math.max(limit, 1), 1000);
        return membershipRepository.findTenantUsers(tenantId, normalizedKeyword, safeLimit);
    }

    /**
     * 按账号或姓名搜索启用的平台账号
     */
    @Override
    public List<InternalTenantUserResponse> searchUsers(String keyword, int limit) {
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (normalizedKeyword.isEmpty()) {
            return List.of();
        }
        int safeLimit = Math.min(Math.max(limit, 1), 50);
        return userAccountRepository.searchActiveUsers(normalizedKeyword, safeLimit);
    }

    /**
     * 批量查询启用账号摘要
     */
    @Override
    public List<InternalTenantUserResponse> getUserSummaries(List<Long> userIds) {
        List<Long> normalizedIds = userIds == null ? List.of() : userIds.stream()
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .distinct()
                .limit(1000)
                .toList();
        return normalizedIds.isEmpty()
                ? List.of()
                : userAccountRepository.findActiveUsersByIds(normalizedIds);
    }

    /**
     * 查询账号在指定租户内的存在性和启用状态
     */
    @Override
    public InternalUserExistenceResponse getExistence(long userId, long tenantId) {
        UserAccount account = userAccountRepository.findById(userId).orElse(null);
        if (account == null) {
            return new InternalUserExistenceResponse(false, null, false);
        }
        boolean belongsToTenant = membershipRepository.countActive(userId, tenantId) > 0;
        boolean active = belongsToTenant && "ACTIVE".equals(account.getStatus());
        return new InternalUserExistenceResponse(
                belongsToTenant,
                belongsToTenant ? tenantId : null,
                active
        );
    }

    /**
     * 查询平台账号是否存在且处于启用状态
     */
    @Override
    public InternalUserStatusResponse getStatus(long userId) {
        UserAccount account = userAccountRepository.findById(userId).orElse(null);
        boolean exists = account != null;
        boolean active = exists && "ACTIVE".equals(account.getStatus());
        return new InternalUserStatusResponse(exists, active);
    }

    /**
     * 创建账号重复业务异常
     */
    private BusinessException usernameExists() {
        return new BusinessException(
                "USERNAME_EXISTS",
                "用户账号已存在，请使用其他账号",
                HttpStatus.CONFLICT
        );
    }
}
