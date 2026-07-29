package com.luyenladau.common.exception;

import com.luyenladau.common.dto.resposne.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@ControllerAdvice
@Slf4j
public class GlobalExceptionHandler {


    @ExceptionHandler(AppException.class)
    ResponseEntity<ApiResponse<?>> handlingCustomException(AppException appException) {
        ErrorCode errorCode = appException.getErrorCode();
        log.error(
                "AppException: code={}, message={}, exception={}",
                errorCode.getCode(),
                errorCode.getMessage(),
                appException.getMessage(),
                appException
        );

        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(errorCode.getCode())
                .message(errorCode.getMessage())
                .result(null)
                .build();

        return ResponseEntity.status(errorCode.getStatusCode()).body(apiResponse);
    }
}
