package com.cargo.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 可预期业务错误。
 *
 * 不要在控制器中直接拼装错误响应，而是抛出本异常，使所有服务可以通过统一方式返回
 * 产品定义的业务错误码与 HTTP 状态码。
 */
public class BusinessException extends RuntimeException {
    // 面向客户端的稳定业务错误码，前端据此决定展示和交互
    private final String code;
    // 与该业务错误匹配的 HTTP 状态，不由调用方在多个位置重复判断
    private final HttpStatus status;

    /**
     * 创建可被全局异常处理器识别的业务异常
     * message 可以直接展示给用户，因此不得包含令牌、密码或内部堆栈信息
     */
    public BusinessException(String code, String message, HttpStatus status) {
        super(message);
        this.code = code;
        this.status = status;
    }

    /** 返回稳定的业务错误码 */
    public String getCode() { return code; }

    /** 返回响应应采用的 HTTP 状态 */
    public HttpStatus getStatus() { return status; }
}
