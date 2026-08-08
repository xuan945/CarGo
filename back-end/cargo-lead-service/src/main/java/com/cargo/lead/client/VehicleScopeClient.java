package com.cargo.lead.client;

import com.cargo.common.exception.BusinessException;
import com.cargo.lead.config.LeadProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 车辆服务客户端，匿名留资时获取可信车辆归属。 */
@Component
public class VehicleScopeClient {
    private final LeadProperties properties;
    private final RestClient client;

    /** 创建车辆服务客户端。 */
    public VehicleScopeClient(LeadProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.vehicleBaseUrl()).build();
    }

    /** 查询已发布车源的可信租户和门店归属。 */
    public Scope requirePublished(String vehicleType, long id) {
        try {
            Scope scope = client.get()
                    .uri("/internal/{vehiclePath}/{id}/lead-scope", vehiclePath(vehicleType), id)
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

    /** 将线索车源类型映射到受信车辆服务路径 */
    private String vehiclePath(String vehicleType) {
        return switch (vehicleType.trim().toUpperCase()) {
            case "NEW" -> "vehicles";
            case "PRE_OWNED" -> "pre-owned-vehicles";
            default -> throw new BusinessException(
                    "INVALID_VEHICLE_TYPE",
                    "车源类型必须为 NEW 或 PRE_OWNED",
                    HttpStatus.BAD_REQUEST
            );
        };
    }

    private BusinessException unavailable() {
        return new BusinessException(
                "VEHICLE_SCOPE_UNAVAILABLE",
                "无法确认意向车辆，请稍后重试",
                HttpStatus.SERVICE_UNAVAILABLE
        );
    }

    public record Scope(long vehicleId, long tenantId, long organizationId) { }
}
