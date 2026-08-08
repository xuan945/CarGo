package com.cargo.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;

// Json 序列化时不包含值为 NULL 的字段
@JsonInclude(JsonInclude.Include.NON_NULL)
/**
 * 所有 REST 接口共用的响应信封。
 *
 * 成功时只输出 code、data、requestId；失败时只输出 code、message、requestId。
 * requestId 用于将前端报错与网关、服务日志关联，调用方应原样记录。
 */
public record ApiResponse<T>(String code, T data, String message, String requestId) {
    /** 构建成功响应；业务数据可为 null，例如无内容的写操作。 */
    public static <T> ApiResponse<T> success(T data, String requestId) {
        return new ApiResponse<>("SUCCESS", data, null, requestId);
    }

    /** 构建失败响应；HTTP 状态码由全局异常处理器决定。 */
    public static <T> ApiResponse<T> fail(String code, String message, String requestId) {
        return new ApiResponse<>(code, null, message, requestId);
    }
}
