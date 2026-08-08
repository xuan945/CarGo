package com.cargo.permission.controller;

import com.cargo.common.exception.BusinessException;
import com.cargo.permission.config.PermissionProperties;
import com.cargo.permission.dto.MembershipProjectionEvent;
import com.cargo.permission.service.MembershipProjectionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 组织成员 Outbox 事件的内部消费入口。
 *
 * MQ 消费适配器或可靠事件转发器将消息投递到此处，权限中心据此刷新关系投影。
 */
@RestController
@RequestMapping("/internal/projections")
public class InternalMembershipProjectionController {
    private final PermissionProperties permissionProperties;
    private final MembershipProjectionService membershipProjectionService;

    /**
     * 创建成员投影消费控制器。
     * Spring 注入内部身份配置和投影业务服务。
     */
    public InternalMembershipProjectionController(
            PermissionProperties permissionProperties,
            MembershipProjectionService membershipProjectionService
    ) {
        this.permissionProperties = permissionProperties;
        this.membershipProjectionService = membershipProjectionService;
    }

    /**
     * 消费一条成员变化事件并刷新关系元组。
     * 只有携带内部服务令牌的转发器或消费者可以调用。
     */
    @PostMapping("/membership")
    public void consume(
            @RequestHeader("X-Internal-Token") String internalToken,
            @Valid @RequestBody MembershipProjectionEvent event
    ) {
        // 拒绝浏览器或未受信服务直接伪造关系投影
        if (permissionProperties.internalToken() == null
                || !permissionProperties.internalToken().equals(internalToken)) {
            throw new BusinessException("INTERNAL_ACCESS_DENIED", "内部服务身份校验失败", HttpStatus.FORBIDDEN);
        }
        membershipProjectionService.consume(event);
    }
}
