package com.cargo.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;

// 失败响应没有 data，成功响应通常没有 message，省略空字段可保持协议稳定且紧凑
@JsonInclude(JsonInclude.Include.NON_NULL)
/**
 * 所有 REST 接口共用的响应信封。
 *
 * 成功时只输出 code、data、requestId；失败时只输出 code、message、requestId。
 * requestId 用于将前端报错与网关、服务日志关联，调用方应原样记录。
 */
public record ApiResponse<T>(String code, T data, String message, String requestId) {
    /**
     * 构建统一成功响应
     * data 可以为空，例如只变更状态、不返回业务负载的写操作
     */
    public static <T> ApiResponse<T> success(T data, String requestId) {
        return new ApiResponse<>("SUCCESS", data, null, requestId);
    }

    /**
     * 构建统一失败响应
     * HTTP 状态码仍由全局异常处理器或 Controller 的 ResponseEntity 决定
     */
    public static <T> ApiResponse<T> fail(String code, String message, String requestId) {
        return new ApiResponse<>(code, null, message, requestId);
    }
}
