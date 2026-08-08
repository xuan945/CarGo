package com.cargo.auction.client;

import com.cargo.auction.config.AuctionProperties;
import com.cargo.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 认证服务客户端，竞价前实时校验账号启用状态。 */
@Component
public class AuthAccountClient {
    private final AuctionProperties properties;
    private final RestClient client;

    public AuthAccountClient(AuctionProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.authBaseUrl()).build();
    }

    public void requireActive(long userId) {
        try {
            AccountStatus status = client.get()
                    .uri("/internal/users/{userId}/status", userId)
                    .header("X-Internal-Token", properties.authInternalToken())
                    .retrieve()
                    .body(AccountStatus.class);
            if (status == null || !status.active()) {
                throw new BusinessException("ACCOUNT_DISABLED", "账号未启用，不能竞价", HttpStatus.FORBIDDEN);
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(
                    "AUTH_SERVICE_UNAVAILABLE",
                    "无法校验账号状态，拒绝竞价",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    private record AccountStatus(boolean exists, boolean active) { }
}
