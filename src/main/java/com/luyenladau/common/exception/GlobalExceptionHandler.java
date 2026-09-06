package com.luyenladau.common.exception;

import com.luyenladau.common.dto.resposne.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.util.Objects;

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

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<?>> handlingValidationException(MethodArgumentNotValidException exception) {
        // Collect all field validation errors
        java.util.Map<String, String> fieldErrors = new java.util.LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage())
        );

        // Use the first error message as the top-level message for backward compatibility
        String firstMessage = fieldErrors.values().stream().findFirst().orElse("Validation failed");
        log.error("Validation errors: {}", fieldErrors);

        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(ErrorCode.INVALID_REQUEST.getCode())
                .message(firstMessage)
                .result(fieldErrors)
                .build();

        return ResponseEntity.badRequest().body(apiResponse);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiResponse<?>> handlingAccessDeniedException(AccessDeniedException exception) {
        ErrorCode errorCode = ErrorCode.ACCESS_DENIED;
        log.error("Access denied: {}", exception.getMessage());

        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(errorCode.getCode())
                .message(errorCode.getMessage())
                .build();

        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(apiResponse);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<?>> handlingUncategorizedException(Exception exception) {
        log.error("Uncategorized exception: {}", exception.getMessage(), exception);

        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(ErrorCode.UNCATEGORIZED_EXCEPTION.getCode())
                .message(ErrorCode.UNCATEGORIZED_EXCEPTION.getMessage())
                .build();

        return ResponseEntity.internalServerError().body(apiResponse);
    }
}
