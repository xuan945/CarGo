package com.cargo.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** 外部购买与竞拍用户登录请求，账号可使用用户名或手机号 */
public record ExternalCustomerLoginRequest(@NotBlank String account,@NotBlank String password) { }
