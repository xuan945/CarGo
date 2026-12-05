package com.cargo.permission.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.exception.BusinessException;
import com.cargo.permission.config.PermissionProperties;
import com.cargo.permission.dto.AbacResolveRequest;
import com.cargo.permission.dto.AbacResolveResponse;
import com.cargo.permission.service.PermissionConfigurationService;
import com.cargo.permission.service.AbacRequestContextClassifier;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 业务服务调用的受信 ABAC 解析接口
 *
 * 只返回安全的行范围和字段脱敏指令，不接收 SQL、表名或字段表达式
 */
@RestController
@RequestMapping("/internal/abac")
public class InternalAbacController {
    private final PermissionConfigurationService service;
    private final PermissionProperties properties;
    private final AbacRequestContextClassifier contextClassifier;

    /** 创建内部 ABAC 解析控制器 */
    public InternalAbacController(
            PermissionConfigurationService service,
            PermissionProperties properties,
            AbacRequestContextClassifier contextClassifier
    ) {
        this.service = service;
        this.properties = properties;
        this.contextClassifier = contextClassifier;
    }

    /** 解析当前用户对指定资源生效的唯一 ABAC 权限包 */
    @PostMapping("/resolve")
    public ApiResponse<AbacResolveResponse> resolve(
            @RequestHeader("X-Internal-Token") String token,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @RequestHeader(value = "X-Original-Client-IP", required = false) String clientIp,
            @RequestHeader(value = "X-Original-User-Agent", required = false) String userAgent,
            @Valid @RequestBody AbacResolveRequest request
    ) {
        requireTrusted(token);

        // 网络、设备和浏览器环境必须由服务端根据原始请求元数据重新判定
        AbacResolveRequest classifiedRequest = new AbacResolveRequest(
                request.userId(),
                request.tenantId(),
                request.organizationId(),
                request.ancestorOrganizationIds(),
                request.descendantOrganizationIds(),
                request.tenantOrganizationIds(),
                request.resourceType(),
                contextClassifier.isTrustedNetwork(clientIp),
                request.tenantTime(),
                contextClassifier.deviceType(userAgent),
                contextClassifier.browser(userAgent)
        );
        return ApiResponse.success(
                service.resolve(classifiedRequest),
                resolveId(requestId)
        );
    }

    /** 校验内部服务令牌 */
    private void requireTrusted(String token) {
        if (!properties.internalToken().equals(token)) {
            throw new BusinessException(
                    "UNTRUSTED_INTERNAL_CALL",
                    "内部服务认证失败",
                    HttpStatus.UNAUTHORIZED
            );
        }
    }

    /** 解析请求追踪 ID */
    private String resolveId(String requestId) {
        return requestId == null || requestId.isBlank()
                ? UUID.randomUUID().toString()
                : requestId;
    }
}
