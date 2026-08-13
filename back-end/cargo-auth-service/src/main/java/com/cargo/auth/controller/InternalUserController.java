package com.cargo.auth.controller;

import com.cargo.auth.config.InternalServiceProperties;
import com.cargo.auth.dto.InternalUserExistenceResponse;
import com.cargo.auth.dto.InternalUserStatusResponse;
import com.cargo.auth.service.InternalUserService;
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
import jakarta.validation.Valid;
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
    private final InternalUserService internalUserService;
    private final InternalServiceProperties internalServiceProperties;

    /**
     * 创建认证服务内部账号接口
     */
    public InternalUserController(
            InternalUserService internalUserService,
            InternalServiceProperties internalServiceProperties
    ) {
        this.internalUserService = internalUserService;
        this.internalServiceProperties = internalServiceProperties;
    }

    /** 创建全新的普通账号，已存在的登录账号不能被覆盖或复用 */
    @PostMapping("/tenant-users")
    public CreatedTenantUserResponse createTenantUser(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody CreateTenantUserRequest request
    ) {
        verifyInternalToken(internalToken);
        return internalUserService.createUser(request);
    }

    /** 将已存在的平台账号加入指定租户 */
    @PostMapping("/{userId}/tenants/{tenantId}")
    public void addUserToTenant(
            @RequestHeader("X-Internal-Token") String internalToken,
            @PathVariable long userId,
            @PathVariable long tenantId
    ) {
        verifyInternalToken(internalToken);
        internalUserService.addUserToTenant(userId, tenantId);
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
        return internalUserService.getTenantUsers(tenantId, keyword, limit);
    }

    /** 平台开通租户时搜索可选的首个管理员，必须提供关键词。 */
    @GetMapping("/search")
    public List<InternalTenantUserResponse> searchUsers(
            @RequestHeader("X-Internal-Token") String internalToken,
            @RequestParam String keyword,
            @RequestParam(defaultValue = "50") int limit
    ) {
        verifyInternalToken(internalToken);
        return internalUserService.searchUsers(keyword, limit);
    }

    /** 供受信组织服务按业务成员 ID 批量读取启用账号摘要。 */
    @PostMapping("/summaries")
    public List<InternalTenantUserResponse> getUserSummaries(
            @RequestHeader("X-Internal-Token") String internalToken,
            @RequestBody List<Long> userIds
    ) {
        verifyInternalToken(internalToken);
        return internalUserService.getUserSummaries(userIds);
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
        return internalUserService.getExistence(userId, tenantId);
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
        return internalUserService.getStatus(userId);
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
