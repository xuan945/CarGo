package com.cargo.vehicle.exception;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 车辆服务全局异常处理器
 *
 * 将业务与参数校验异常包装为统一响应
 * 不向客户端泄露数据库、令牌或内部服务异常详情
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    /** 返回预期业务错误 */
    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiResponse<Void>> business(BusinessException exception, HttpServletRequest request) {
        return ResponseEntity.status(exception.getStatus()).body(
                ApiResponse.fail(
                        exception.getCode(),
                        exception.getMessage(),
                        requestId(request)
                )
        );
    }
    /** 返回基础参数校验错误 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> validation(MethodArgumentNotValidException exception, HttpServletRequest request) {
        String message = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(error -> error.getDefaultMessage())
                .orElse("请求参数不合法");
        return ResponseEntity.badRequest().body(
                ApiResponse.fail("VALIDATION_ERROR", message, requestId(request))
        );
    }
    /** 缺失认证头返回 401，其他必填请求头缺失返回 400 */
    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ApiResponse<Void>> missingHeader(MissingRequestHeaderException exception, HttpServletRequest request) {
        boolean authorizationHeader = "Authorization".equalsIgnoreCase(exception.getHeaderName());
        String code = authorizationHeader ? "UNAUTHENTICATED" : "MISSING_REQUEST_HEADER";
        String message = authorizationHeader ? "未登录或令牌无效" : "缺少请求头：" + exception.getHeaderName();
        HttpStatus status = authorizationHeader ? HttpStatus.UNAUTHORIZED : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(
                ApiResponse.fail(code, message, requestId(request))
        );
    }
    /** 返回未预期系统错误 */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> unexpected(Exception exception, HttpServletRequest request) {
        return ResponseEntity.internalServerError().body(
                ApiResponse.fail("INTERNAL_ERROR", "服务暂时不可用", requestId(request))
        );
    }
    /** 读取或生成请求 ID */
    private String requestId(HttpServletRequest request) {
        String value = request.getHeader("X-Request-Id");
        return value == null || value.isBlank()
                ? UUID.randomUUID().toString()
                : value;
    }
}
