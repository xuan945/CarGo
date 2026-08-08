package com.cargo.auth.exception;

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
 * 将领域异常和参数校验异常转换为统一 API 响应。
 * 避免 Spring 默认错误页泄露内部实现细节。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException exception, HttpServletRequest request) {
        ApiResponse<Void> response = ApiResponse.fail(
                exception.getCode(),
                exception.getMessage(),
                requestId(request)
        );
        return ResponseEntity.status(exception.getStatus()).body(response);
    }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException exception, HttpServletRequest request) {
        // 仅返回首个字段错误，保持接口信息简洁且不泄露其余输入内容
        String message = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(error -> error.getDefaultMessage())
                .orElse("请求参数不合法");
        ApiResponse<Void> response = ApiResponse.fail(
                "VALIDATION_ERROR",
                message,
                requestId(request)
        );
        return ResponseEntity.badRequest().body(response);
    }
    /** 缺失认证头返回 401，其他必填请求头缺失返回 400。 */
    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ApiResponse<Void>> handleMissingRequestHeader(
            MissingRequestHeaderException exception,
            HttpServletRequest request
    ) {
        boolean authorizationHeader = "Authorization".equalsIgnoreCase(exception.getHeaderName());
        String code = authorizationHeader ? "UNAUTHENTICATED" : "MISSING_REQUEST_HEADER";
        String message = authorizationHeader ? "未登录或令牌无效" : "缺少请求头：" + exception.getHeaderName();
        HttpStatus status = authorizationHeader ? HttpStatus.UNAUTHORIZED : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(ApiResponse.fail(code, message, requestId(request)));
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception exception, HttpServletRequest request) {
        // 详细异常应由日志系统记录；响应仅提供 requestId 供运维排查
        ApiResponse<Void> response = ApiResponse.fail(
                "INTERNAL_ERROR",
                "服务暂时不可用",
                requestId(request)
        );
        return ResponseEntity.internalServerError().body(response);
    }
    private String requestId(HttpServletRequest request) {
        String value = request.getHeader("X-Request-Id");
        if (value == null || value.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return value;
    }
}
