package com.cargo.permission.exception;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.exception.BusinessException;
import com.cargo.permission.dto.AuditContext;
import com.cargo.permission.service.PermissionAuditService;
import com.cargo.permission.token.AccessTokenVerifier;
import com.cargo.permission.token.CurrentUser;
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
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 权限服务全局异常处理器
 *
 * 将认证、授权、目录和参数校验异常转换为统一 JSON 响应
 * 本类不记录敏感请求内容，也不会向调用方暴露堆栈或内部策略细节
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final PermissionAuditService permissionAuditService;
    private final AccessTokenVerifier accessTokenVerifier;

    /**
     * 创建权限服务异常处理器
     * 注入审计服务以留存业务建模器拒绝记录
     */
    public GlobalExceptionHandler(
            PermissionAuditService permissionAuditService,
            AccessTokenVerifier accessTokenVerifier
    ) {
        this.permissionAuditService = permissionAuditService;
        this.accessTokenVerifier = accessTokenVerifier;
    }

    /**
     * 返回可预期的业务错误
     * 使用业务异常定义的错误码和 HTTP 状态
     */
    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiResponse<Void>> handleBusiness(
            BusinessException exception,
            HttpServletRequest request
    ) {
        auditRejectedModelerRequest(request);
        ApiResponse<Void> response = ApiResponse.fail(
                exception.getCode(),
                exception.getMessage(),
                requestId(request)
        );
        return ResponseEntity.status(exception.getStatus()).body(response);
    }

    /**
     * 返回基础请求参数校验错误
     * 只返回首个字段错误，避免回显冗余输入内容
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> handleValidation(
            MethodArgumentNotValidException exception,
            HttpServletRequest request
    ) {
        auditRejectedModelerRequest(request);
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
     * 返回缺失必填请求头错误
     * 缺失认证头属于未认证请求，不应被误报为服务内部异常
     */
    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ApiResponse<Void>> handleMissingRequestHeader(
            MissingRequestHeaderException exception,
            HttpServletRequest request
    ) {
        String headerName = exception.getHeaderName();
        boolean authorizationHeader = "Authorization".equalsIgnoreCase(headerName);
        String code = authorizationHeader ? "UNAUTHENTICATED" : "MISSING_REQUEST_HEADER";
        String message = authorizationHeader ? "未登录或令牌无效" : "缺少请求头：" + headerName;
        HttpStatus status = authorizationHeader ? HttpStatus.UNAUTHORIZED : HttpStatus.BAD_REQUEST;
        ApiResponse<Void> response = ApiResponse.fail(code, message, requestId(request));
        return ResponseEntity.status(status).body(response);
    }

    /**
     * 返回未找到的 HTTP 路径错误
     * 未启用的端点不能被统一包装为 500 服务异常
     */
    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiResponse<Void>> handleNotFound(
            NoResourceFoundException exception,
            HttpServletRequest request
    ) {
        ApiResponse<Void> response = ApiResponse.fail(
                "NOT_FOUND",
                "请求路径不存在",
                requestId(request)
        );
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    /**
     * 返回未预期系统错误
     * 响应保持通用，调用方可使用 requestId 定位服务端日志
     */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> handleUnexpected(
            Exception exception,
            HttpServletRequest request
    ) {
        auditRejectedModelerRequest(request);
        LOGGER.error(
                "Unhandled permission service exception: method={}, path={}, requestId={}",
                request.getMethod(),
                request.getRequestURI(),
                requestId(request),
                exception
        );
        ApiResponse<Void> response = ApiResponse.fail(
                "INTERNAL_ERROR",
                "服务暂时不可用",
                requestId(request)
        );
        return ResponseEntity.internalServerError().body(response);
    }

    /**
     * 读取或生成请求追踪 ID
     * 优先复用网关传递的 X-Request-Id
     */
    private String requestId(HttpServletRequest request) {
        String requestId = request.getHeader("X-Request-Id");
        if (requestId == null || requestId.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return requestId;
    }

    /**
     * 记录已认证用户被拒绝的业务建模器请求
     * 令牌本身无效时无法确定租户，直接跳过数据库审计
     */
    private void auditRejectedModelerRequest(HttpServletRequest request) {
        if (!request.getRequestURI().startsWith("/api/v1/modeler")) {
            return;
        }
        try {
            CurrentUser currentUser = accessTokenVerifier.verify(request.getHeader("Authorization"));
            String resourceId = request.getMethod() + " " + request.getRequestURI();
            if (resourceId.length() > 128) {
                resourceId = resourceId.substring(0, 128);
            }
            permissionAuditService.recordFailure(
                    new AuditContext(currentUser.tenantId(), currentUser.userId(), requestId(request)),
                    "BUSINESS_MODEL_REQUEST_REJECTED",
                    "business_model",
                    resourceId
            );
        } catch (RuntimeException ignored) {
            // 无法可信解析身份时不写入伪造租户审计
        }
    }
}
