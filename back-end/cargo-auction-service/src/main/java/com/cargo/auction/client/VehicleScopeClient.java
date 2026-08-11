package com.cargo.auction.client;

import com.cargo.auction.config.AuctionProperties;
import com.cargo.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 车辆服务客户端，获取已发布二手车车源的可信归属。 */
@Component
public class VehicleScopeClient {
    private final AuctionProperties properties;
    private final RestClient client;

    public VehicleScopeClient(AuctionProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.vehicleBaseUrl()).build();
    }

    public Scope requirePublished(long vehicleId) {
        try {
            Scope scope = client.get()
                    .uri("/internal/pre-owned-vehicles/{id}/auction-scope", vehicleId)
                    .header("X-Internal-Token", properties.vehicleInternalToken())
                    .retrieve()
                    .body(Scope.class);
            if (scope == null) {
                throw unavailable();
            }
            return scope;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    /** 同步拍卖发布、下架和结拍后的二手车展示状态。 */
    public void changeAuctionStatus(long vehicleId, long tenantId, String status) {
        try {
            client.post()
                    .uri(uri -> uri.path("/internal/pre-owned-vehicles/{id}/auction-status")
                            .queryParam("tenantId", tenantId)
                            .queryParam("status", status)
                            .build(vehicleId))
                    .header("X-Internal-Token", properties.vehicleInternalToken())
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    private BusinessException unavailable() {
        return new BusinessException(
                "PRE_OWNED_SCOPE_UNAVAILABLE",
                "无法确认已发布二手车车源",
                HttpStatus.SERVICE_UNAVAILABLE
        );
    }

    public record Scope(long preOwnedVehicleId, long tenantId, long organizationId) { }
}
