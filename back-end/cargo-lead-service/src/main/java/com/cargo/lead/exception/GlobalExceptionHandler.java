package com.cargo.lead.exception;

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

/** 线索服务统一异常处理器，不回显敏感请求内容。 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    /** 处理业务异常。 */
    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiResponse<Void>> business(
            BusinessException exception,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(exception.getStatus()).body(ApiResponse.fail(
                exception.getCode(),
                exception.getMessage(),
                resolveRequestId(request)
        ));
    }

    /** 处理请求参数校验异常。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> validation(
            MethodArgumentNotValidException exception,
            HttpServletRequest request
    ) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(error -> error.getDefaultMessage())
                .orElse("请求参数不合法");
        return ResponseEntity.badRequest().body(ApiResponse.fail(
                "VALIDATION_ERROR",
                message,
                resolveRequestId(request)
        ));
    }

    /** 缺失认证头返回 401，其他必填请求头缺失返回 400。 */
    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ApiResponse<Void>> missingHeader(
            MissingRequestHeaderException exception,
            HttpServletRequest request
    ) {
        boolean authorizationHeader = "Authorization".equalsIgnoreCase(exception.getHeaderName());
        String code = authorizationHeader ? "UNAUTHENTICATED" : "MISSING_REQUEST_HEADER";
        String message = authorizationHeader ? "未登录或令牌无效" : "缺少请求头：" + exception.getHeaderName();
        HttpStatus status = authorizationHeader ? HttpStatus.UNAUTHORIZED : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(ApiResponse.fail(code, message, resolveRequestId(request)));
    }

    /** 处理未预期系统异常，不向客户端暴露内部信息。 */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> unexpected(Exception exception, HttpServletRequest request) {
        return ResponseEntity.internalServerError().body(ApiResponse.fail(
                "INTERNAL_ERROR",
                "服务暂时不可用",
                resolveRequestId(request)
        ));
    }

    private String resolveRequestId(HttpServletRequest request) {
        String value = request.getHeader("X-Request-Id");
        return value == null || value.isBlank() ? UUID.randomUUID().toString() : value;
    }
}
