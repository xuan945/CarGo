package com.cargo.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 外部购买与竞拍用户注册请求，不对应数据库表，密码只用于 BCrypt 编码 */
public record ExternalCustomerRegisterRequest(
        @NotBlank @Size(max=64) String username,
        @NotBlank @Pattern(regexp="^1[3-9]\\d{9}$") String mobile,
        @NotBlank @Size(min=8,max=128) String password
) { }
