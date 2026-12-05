package com.cargo.flashsale.exception;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.exception.BusinessException;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 秒杀服务统一异常处理器
 *
 * 将业务异常和参数错误包装为公共响应结构，不回显 Redis、Lua、库存或消息队列细节。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    /** 返回可预期的秒杀业务错误 */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> business(BusinessException exception) {
        ApiResponse<Void> response = ApiResponse.fail(
                exception.getCode(),
                exception.getMessage(),
                requestId()
        );
        return ResponseEntity.status(exception.getStatus()).body(response);
    }

    /** 返回请求 DTO 基础校验错误 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> validation() {
        ApiResponse<Void> response = ApiResponse.fail(
                "INVALID_REQUEST",
                "请求参数不合法",
                requestId()
        );
        return ResponseEntity.badRequest().body(response);
    }

    /** 将未预期异常转换为不包含内部实现细节的通用错误 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> unknown() {
        ApiResponse<Void> response = ApiResponse.fail(
                "INTERNAL_ERROR",
                "服务暂时不可用",
                requestId()
        );
        return ResponseEntity.internalServerError().body(response);
    }

    /** 为异常响应生成独立请求追踪标识 */
    private String requestId() {
        return UUID.randomUUID().toString();
    }
}
