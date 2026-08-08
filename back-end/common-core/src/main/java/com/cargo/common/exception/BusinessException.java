package com.cargo.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 可预期业务错误。
 *
 * 不要在控制器中直接拼装错误响应，而是抛出本异常，使所有服务可以通过统一方式返回
 * 产品定义的业务错误码与 HTTP 状态码。
 */
public class BusinessException extends RuntimeException {
    private final String code;
    private final HttpStatus status;

    public BusinessException(String code, String message, HttpStatus status) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public String getCode() { return code; }
    public HttpStatus getStatus() { return status; }
}
