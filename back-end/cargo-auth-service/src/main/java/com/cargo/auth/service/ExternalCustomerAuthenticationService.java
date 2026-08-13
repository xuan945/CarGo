package com.cargo.auth.service;

import com.cargo.auth.dto.ExternalCustomerLoginRequest;
import com.cargo.auth.dto.ExternalCustomerRegisterRequest;
import com.cargo.auth.dto.ExternalCustomerSessionResponse;

/** 外部购买和竞拍账号的认证用例接口。 */
public interface ExternalCustomerAuthenticationService {
    ExternalCustomerSessionResponse register(ExternalCustomerRegisterRequest request);
    ExternalCustomerSessionResponse login(ExternalCustomerLoginRequest request);
}
