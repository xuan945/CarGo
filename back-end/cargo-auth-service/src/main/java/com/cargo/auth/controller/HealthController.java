package com.cargo.auth.controller;

import com.cargo.common.api.ApiResponse;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 服务健康检查控制器
 * 向 Docker、Nginx 或负载均衡器提供存活探针
 */
@RestController
public class HealthController {
    @GetMapping("/actuator/health")
    /**
     * 返回服务存活状态。
     * 供容器和负载均衡器进行健康检查。
     */
    public ApiResponse<Map<String, String>> health() {
        Map<String, String> status = Map.of("status", "UP");
        return ApiResponse.success(status, RequestIdHolder.get());
    }
}
