package com.cargo.auth.dto;

/** 外部交易用户会话响应，不包含后台租户与权限信息 */
public record ExternalCustomerSessionResponse(long customerId,String username,String accessToken,long expiresIn) { }
