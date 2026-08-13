package com.cargo.auth.controller;

import com.cargo.auth.config.InternalServiceProperties;
import com.cargo.auth.dto.RevokeUserSessionsRequest;
import com.cargo.auth.service.SessionRevocationService;
import com.cargo.common.exception.BusinessException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * session 控制器
 *
 * 为组织状态协同提供批量 session 撤销能力，不接受浏览器直接调用。
 */
@RestController
@RequestMapping("/internal/sessions")
public class InternalSessionController {
    private final SessionRevocationService revocationService;
    private final InternalServiceProperties properties;

    /**
     * 创建认证会话内部接口控制器
     */
    public InternalSessionController(
            SessionRevocationService revocationService,
            InternalServiceProperties properties
    ) {
        this.revocationService = revocationService;
        this.properties = properties;
    }

    /**
     * 批量撤销用户的全部登录令牌（与 mq 方式调用的服务相同，属于另一种主动调用通道）
     */
    @PostMapping("/revoke")
    public void revoke(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody RevokeUserSessionsRequest request
    ) {
        boolean valid = properties.token() != null
                && !properties.token().isBlank()
                && properties.token().equals(internalToken);
        if (!valid) {
            throw new BusinessException("INTERNAL_ACCESS_DENIED", "内部服务身份校验失败", HttpStatus.FORBIDDEN);
        }
        revocationService.revokeUsers(request.userIds());
    }
}
