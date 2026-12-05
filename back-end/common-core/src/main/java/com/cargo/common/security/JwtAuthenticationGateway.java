package com.cargo.common.security;

/**
 * JWT 请求认证适配接口
 *
 * 每个服务独立实现自己的令牌校验器并返回可信身份对象。
 */
public interface JwtAuthenticationGateway {

    /**
     * 校验 Bearer JWT 并返回当前服务使用的可信身份
     * 实现必须校验签名、过期时间与令牌撤销状态，失败时抛出统一业务异常
     */
    Object authenticate(String authorizationHeader);
}
