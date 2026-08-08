package com.cargo.auth.controller;

import com.cargo.auth.config.InternalServiceProperties;
import com.cargo.auth.dto.InternalUserExistenceResponse;
import com.cargo.auth.dto.InternalUserStatusResponse;
import com.cargo.auth.entity.UserAccount;
import com.cargo.auth.repository.UserAccountRepository;
import com.cargo.auth.repository.UserTenantMembershipRepository;
import com.cargo.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.security.crypto.password.PasswordEncoder;
import jakarta.validation.Valid;
import org.springframework.dao.DuplicateKeyException;
import com.cargo.auth.dto.CreateTenantAdminRequest;
import com.cargo.auth.dto.CreatedTenantAdminResponse;
import com.cargo.auth.dto.CreateTenantUserRequest;
import com.cargo.auth.dto.CreatedTenantUserResponse;
import com.cargo.auth.dto.InternalTenantUserResponse;
import java.util.List;

/**
 * 认证服务内部账号查询接口。
 *
 * 仅向配置了内部服务令牌的后端服务公开账号存在性、租户归属与启用状态。
 * 本类不返回密码哈希、手机号或其他认证敏感信息。
 */
@RestController
@RequestMapping("/internal/users")
public class InternalUserController {
    private final UserAccountRepository userAccountRepository;
    private final InternalServiceProperties internalServiceProperties;
    private final PasswordEncoder passwordEncoder;
    private final UserTenantMembershipRepository membershipRepository;

    /**
     * 创建内部账号查询控制器。
     * Spring 注入账号查询仓储和内部服务鉴权配置。
     */
    public InternalUserController(
            UserAccountRepository userAccountRepository,
            InternalServiceProperties internalServiceProperties,
            PasswordEncoder passwordEncoder,
            UserTenantMembershipRepository membershipRepository
    ) {
        this.userAccountRepository = userAccountRepository;
        this.internalServiceProperties = internalServiceProperties;
        this.passwordEncoder = passwordEncoder;
        this.membershipRepository = membershipRepository;
    }

    /**
     * 为已创建的租户建立首个管理员账号。
     * 仅供组织服务的租户开通编排调用，密码只在本方法内完成 BCrypt 编码。
     */
    @PostMapping("/tenant-admins")
    public CreatedTenantAdminResponse createTenantAdmin(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody CreateTenantAdminRequest request
    ) {
        verifyInternalToken(internalToken);
        String username = request.username().trim();
        UserAccount existing = userAccountRepository.findByAccount(username).orElse(null);
        if (existing != null) {
            membershipRepository.add(existing.getId(), request.tenantId(), false);
            return new CreatedTenantAdminResponse(existing.getId(), request.tenantId(), existing.getUsername());
        }
        UserAccount account = new UserAccount(
                0L, request.tenantId(), username, null,
                passwordEncoder.encode(request.password()), "ACTIVE", 0L
        );
        try {
            userAccountRepository.create(account);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException("USERNAME_EXISTS", "管理员账号已存在", HttpStatus.CONFLICT);
        }
        UserAccount saved = userAccountRepository.findByAccount(username)
                .orElseThrow(() -> new IllegalStateException("租户管理员保存后无法读取"));
        membershipRepository.add(saved.getId(), request.tenantId(), true);
        return new CreatedTenantAdminResponse(saved.getId(), request.tenantId(), saved.getUsername());
    }

    /** 创建全新的普通账号，已存在的登录账号不能被覆盖或复用 */
    @PostMapping("/tenant-users")
    public CreatedTenantUserResponse createTenantUser(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody CreateTenantUserRequest request
    ) {
        verifyInternalToken(internalToken);
        String username = request.username().trim();
        if (userAccountRepository.findByAccount(username).isPresent()) {
            throw new BusinessException("USERNAME_EXISTS", "用户账号已存在，请使用其他账号", HttpStatus.CONFLICT);
        }

        long defaultTenantId = request.tenantId() == null ? 1L : request.tenantId();
        UserAccount account = new UserAccount(
                0L,
                defaultTenantId,
                username,
                request.fullName().trim(),
                passwordEncoder.encode(request.password()),
                "ACTIVE",
                0L
        );
        try {
            userAccountRepository.create(account);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException("USERNAME_EXISTS", "用户账号已存在，请使用其他账号", HttpStatus.CONFLICT);
        }
        account = userAccountRepository.findByAccount(username)
                .orElseThrow(() -> new IllegalStateException("用户保存后无法读取"));
        if (request.tenantId() != null) {
            membershipRepository.add(account.getId(), request.tenantId(), false);
        }
        return new CreatedTenantUserResponse(
                account.getId(),
                request.tenantId(),
                account.getUsername(),
                account.getFullName()
        );
    }

    /** 将已存在的平台账号加入指定租户 */
    @PostMapping("/{userId}/tenants/{tenantId}")
    public void addUserToTenant(
            @RequestHeader("X-Internal-Token") String internalToken,
            @PathVariable long userId,
            @PathVariable long tenantId
    ) {
        verifyInternalToken(internalToken);
        UserAccount account = userAccountRepository.findById(userId)
                .orElseThrow(() -> new BusinessException("USER_NOT_FOUND", "用户不存在", HttpStatus.NOT_FOUND));
        if (!"ACTIVE".equals(account.getStatus())) {
            throw new BusinessException("USER_NOT_AVAILABLE", "用户账号不可用", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        membershipRepository.add(userId, tenantId, false);
    }

    /** 给受信组织服务查询一个租户内的账号，支持姓名或登录账号关键词。 */
    @GetMapping
    public List<InternalTenantUserResponse> getTenantUsers(
            @RequestHeader("X-Internal-Token") String internalToken,
            @RequestParam long tenantId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "100") int limit
    ) {
        verifyInternalToken(internalToken);
        return membershipRepository.findTenantUsers(tenantId, keyword == null ? null : keyword.trim(), Math.min(Math.max(limit, 1), 1000));
    }

    /** 平台开通租户时搜索可选的首个管理员，必须提供关键词。 */
    @GetMapping("/search")
    public List<InternalTenantUserResponse> searchUsers(
            @RequestHeader("X-Internal-Token") String internalToken,
            @RequestParam String keyword,
            @RequestParam(defaultValue = "50") int limit
    ) {
        verifyInternalToken(internalToken);
        String normalized = keyword == null ? "" : keyword.trim();
        if (normalized.isEmpty()) return List.of();
        return userAccountRepository.searchActiveUsers(normalized, Math.min(Math.max(limit, 1), 50));
    }

    /** 供受信组织服务按业务成员 ID 批量读取启用账号摘要。 */
    @PostMapping("/summaries")
    public List<InternalTenantUserResponse> getUserSummaries(
            @RequestHeader("X-Internal-Token") String internalToken,
            @RequestBody List<Long> userIds
    ) {
        verifyInternalToken(internalToken);
        List<Long> normalized=userIds == null ? List.of() : userIds.stream()
                .filter(java.util.Objects::nonNull)
                .filter(id -> id > 0)
                .distinct()
                .limit(1000)
                .toList();
        return normalized.isEmpty() ? List.of() : userAccountRepository.findActiveUsersByIds(normalized);
    }

    /**
     * 查询账号是否存在、属于指定租户且处于启用状态。
     * 调用方必须携带受信服务共享令牌。
     */
    @GetMapping("/{userId}/existence")
    public InternalUserExistenceResponse getExistence(
            @RequestHeader("X-Internal-Token") String internalToken,
            @PathVariable long userId,
            @RequestParam long tenantId
    ) {
        // 内部接口使用 X-Internal-Token 代替服务身份凭证
        verifyInternalToken(internalToken);
        UserAccount account = userAccountRepository.findById(userId).orElse(null);
        if (account == null) {
            return new InternalUserExistenceResponse(false, null, false);
        }

        // 租户不一致时不向调用方泄露账号是否在其他租户存在
        boolean belongsToTenant = membershipRepository.countActive(userId, tenantId) > 0;
        boolean active = belongsToTenant && "ACTIVE".equals(account.getStatus());
        return new InternalUserExistenceResponse(belongsToTenant, belongsToTenant ? tenantId : null, active);
    }

    /**
     * 查询账号当前是否启用
     * 该接口用于跨租户公开竞价，不返回账号所属租户
     */
    @GetMapping("/{userId}/status")
    public InternalUserStatusResponse getStatus(
            @RequestHeader("X-Internal-Token") String internalToken,
            @PathVariable long userId
    ) {
        // 内部接口使用 X-Internal-Token 代替服务身份凭证
        verifyInternalToken(internalToken);
        UserAccount account = userAccountRepository.findById(userId).orElse(null);
        boolean exists = account != null;
        boolean active = exists && "ACTIVE".equals(account.getStatus());
        return new InternalUserStatusResponse(exists, active);
    }

    /**
     * 校验受信服务令牌。
     * 未配置或不匹配时拒绝内部调用。
     */
    private void verifyInternalToken(String internalToken) {
        // 获取系统配置的 internalToken
        String configuredToken = internalServiceProperties.token();
        boolean tokenConfigured = configuredToken != null && !configuredToken.isBlank();
        boolean tokenMatches = tokenConfigured && configuredToken.equals(internalToken);
        if (!tokenMatches) {
            throw new BusinessException("INTERNAL_ACCESS_DENIED", "内部服务身份校验失败", HttpStatus.FORBIDDEN);
        }
    }
}
