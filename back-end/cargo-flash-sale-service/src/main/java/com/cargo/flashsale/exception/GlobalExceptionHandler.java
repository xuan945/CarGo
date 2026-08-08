package com.cargo.flashsale.exception;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.exception.BusinessException;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 秒杀服务统一异常处理，不回显内部库存与缓存细节 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(BusinessException.class) public ResponseEntity<ApiResponse<Void>> business(BusinessException exception){return ResponseEntity.status(exception.getStatus()).body(ApiResponse.fail(exception.getCode(),exception.getMessage(),UUID.randomUUID().toString()));}
    @ExceptionHandler(MethodArgumentNotValidException.class) public ResponseEntity<ApiResponse<Void>> validation(){return ResponseEntity.badRequest().body(ApiResponse.fail("INVALID_REQUEST","请求参数不合法",UUID.randomUUID().toString()));}
    @ExceptionHandler(Exception.class) public ResponseEntity<ApiResponse<Void>> unknown(){return ResponseEntity.internalServerError().body(ApiResponse.fail("INTERNAL_ERROR","服务暂时不可用",UUID.randomUUID().toString()));}
}
