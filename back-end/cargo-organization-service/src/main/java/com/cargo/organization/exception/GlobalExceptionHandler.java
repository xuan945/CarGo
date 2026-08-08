package com.cargo.organization.exception;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 组织服务全局异常处理器。
 *
 * 将认证、组织和参数校验异常转换为统一 JSON 响应，避免向客户端泄露堆栈信息。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 返回预期业务错误。
     * 使用异常中携带的 HTTP 状态和业务错误码。
     */
    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiResponse<Void>> handleBusiness(
            BusinessException exception,
            HttpServletRequest request
    ) {
        ApiResponse<Void> response = ApiResponse.fail(
                exception.getCode(),
                exception.getMessage(),
                requestId(request)
        );
        return ResponseEntity.status(exception.getStatus()).body(response);
    }

    /**
     * 返回请求参数校验错误。
     * 仅返回第一个字段错误，避免响应包含冗余输入信息。
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> handleValidation(
            MethodArgumentNotValidException exception,
            HttpServletRequest request
    ) {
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

    /**
     * 返回缺失必填请求头错误。
     * 缺失认证头必须返回 401，允许客户端使用 refresh token 恢复会话。
     */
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

    /**
     * 返回未预期系统错误。
     * 详细异常应写入服务日志，响应只提供追踪 ID。
     */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception exception, HttpServletRequest request) {
        String requestId = requestId(request);
        LOGGER.error(
                "Unhandled organization service error, requestId={}, method={}, path={}",
                requestId,
                request.getMethod(),
                request.getRequestURI(),
                exception
        );
        ApiResponse<Void> response = ApiResponse.fail(
                "INTERNAL_ERROR",
                "服务暂时不可用",
                requestId
        );
        return ResponseEntity.internalServerError().body(response);
    }

    /**
     * 获取当前请求追踪 ID。
     * 优先透传网关请求头，缺失时生成 UUID。
     */
    private String requestId(HttpServletRequest request) {
        String requestId = request.getHeader("X-Request-Id");
        if (requestId == null || requestId.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return requestId;
    }
}
