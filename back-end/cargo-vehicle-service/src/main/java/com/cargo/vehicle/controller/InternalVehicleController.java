package com.cargo.vehicle.controller;

import com.cargo.common.exception.BusinessException;
import com.cargo.vehicle.config.InternalServiceProperties;
import com.cargo.vehicle.dto.InternalPreOwnedScopeResponse;
import com.cargo.vehicle.dto.InternalVehicleScopeResponse;
import com.cargo.vehicle.service.InternalVehicleService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 受信车辆归属查询接口
 *
 * 仅返回已发布车辆的主键、租户和门店归属，
 * 不暴露 VIN、成本或检测报告。
 */
@RestController
@RequestMapping("/internal")
public class InternalVehicleController {
    private final InternalVehicleService internalVehicleService;
    private final InternalServiceProperties properties;

    /** 创建受信车辆查询控制器。 */
    public InternalVehicleController(
            InternalVehicleService internalVehicleService,
            InternalServiceProperties properties
    ) {
        this.internalVehicleService = internalVehicleService;
        this.properties = properties;
    }

    /** 返回已发布新车的租户和门店归属。 */
    @GetMapping("/vehicles/{id}/lead-scope")
    public InternalVehicleScopeResponse vehicleScope(
            @RequestHeader("X-Internal-Token") String token,
            @PathVariable long id
    ) {
        verifyToken(token);
        return internalVehicleService.getPublishedVehicleScope(id);
    }

    /** 返回已发布二手车的线索归属，并保持与新车线索接口一致。 */
    @GetMapping("/pre-owned-vehicles/{id}/lead-scope")
    public InternalVehicleScopeResponse preOwnedLeadScope(
            @RequestHeader("X-Internal-Token") String token,
            @PathVariable long id
    ) {
        verifyToken(token);
        return internalVehicleService.getPublishedPreOwnedVehicleScope(id);
    }

    /** 返回已发布二手车车源的租户和卖方门店归属。 */
    @GetMapping("/pre-owned-vehicles/{id}/auction-scope")
    public InternalPreOwnedScopeResponse preOwnedScope(
            @RequestHeader("X-Internal-Token") String token,
            @PathVariable long id
    ) {
        verifyToken(token);
        return internalVehicleService.getPublishedPreOwnedAuctionScope(id);
    }

    /** 受信拍卖服务同步二手车在拍卖期间的展示状态。 */
    @PostMapping("/pre-owned-vehicles/{id}/auction-status")
    public void changePreOwnedAuctionStatus(
            @RequestHeader("X-Internal-Token") String token,
            @PathVariable long id,
            @RequestParam long tenantId,
            @RequestParam String status
    ) {
        verifyToken(token);
        internalVehicleService.changePreOwnedAuctionStatus(id, tenantId, status);
    }

    /** 校验受信服务令牌。 */
    private void verifyToken(String token) {
        boolean valid = properties.token() != null
                && !properties.token().isBlank()
                && properties.token().equals(token);
        if (!valid) {
            throw new BusinessException(
                    "INTERNAL_ACCESS_DENIED",
                    "内部服务身份校验失败",
                    HttpStatus.FORBIDDEN
            );
        }
    }

}
