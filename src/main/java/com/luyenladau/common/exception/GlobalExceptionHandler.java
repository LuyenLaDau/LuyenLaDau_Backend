package com.luyenladau.common.exception;

import com.luyenladau.common.dto.resposne.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.validation.FieldError;

import java.util.Objects;

@ControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    ResponseEntity<ApiResponse<?>> handlingResponseStatus(org.springframework.web.server.ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(ApiResponse.builder()
                .code(error.getStatusCode().value()).message(error.getReason()).build());
    }
    @ExceptionHandler(org.springframework.dao.OptimisticLockingFailureException.class)
    ResponseEntity<ApiResponse<?>> staleContent(Exception error) {
        return ResponseEntity.status(409).body(ApiResponse.builder().code(ErrorCode.STALE_CONTENT.getCode()).message(ErrorCode.STALE_CONTENT.getMessage()).build());
    }
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    ResponseEntity<ApiResponse<?>> conflictingData(org.springframework.dao.DataIntegrityViolationException error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                    && "uq_users_username_ci".equalsIgnoreCase(violation.getConstraintName())) {
                return ResponseEntity.status(409).body(ApiResponse.builder()
                        .code(ErrorCode.USERNAME_ALREADY_EXISTS.getCode())
                        .message(ErrorCode.USERNAME_ALREADY_EXISTS.getMessage()).build());
            }
        }
        return ResponseEntity.status(409).body(ApiResponse.builder().code(1002)
                .message("Thông tin này đã được sử dụng hoặc đang liên quan tới dữ liệu khác. Vui lòng tải lại và thử lại.").build());
    }
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<ApiResponse<?>> uploadTooLarge(Exception error) {
        return ResponseEntity.status(413).body(ApiResponse.builder().code(1000).message("CV must not exceed 10 MB").build());
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ApiResponse<?>> handlingMethodValidation(HandlerMethodValidationException exception) {
        if (exception.isForReturnValue()) {
            return handlingUncategorizedException(exception);
        }
        java.util.Map<String, String> errors = new java.util.LinkedHashMap<>();
        exception.getAllValidationResults().forEach(result -> {
            String parameter = Objects.toString(result.getMethodParameter().getParameterName(), "request");
            String path = parameter + (result.getContainerIndex() == null ? "" : "[" + result.getContainerIndex() + "]");
            result.getResolvableErrors().forEach(error -> {
                String key = path + (error instanceof FieldError field ? "." + field.getField() : "");
                errors.putIfAbsent(key, Objects.toString(error.getDefaultMessage(), "Invalid value"));
            });
        });
        return ResponseEntity.badRequest().body(ApiResponse.builder()
                .code(ErrorCode.INVALID_REQUEST.getCode())
                .message(errors.values().stream().findFirst().orElse("Validation failed"))
                .result(errors).build());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiResponse<?>> handlingInvalidParameter(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.badRequest().body(ApiResponse.builder()
                .code(ErrorCode.INVALID_REQUEST.getCode())
                .message("Invalid request parameter: " + exception.getName())
                .build());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiResponse<?>> handlingUnreadableRequest(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(ApiResponse.builder()
                .code(ErrorCode.INVALID_REQUEST.getCode())
                .message("Invalid JSON request or field type")
                .build());
    }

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

    @ExceptionHandler(EmailVerificationRequiredException.class)
    ResponseEntity<ApiResponse<?>> verificationRequired(EmailVerificationRequiredException error) {
        return ResponseEntity.status(error.getErrorCode().getStatusCode()).body(ApiResponse.builder()
                .code(error.getErrorCode().getCode()).message(error.getErrorCode().getMessage())
                .result(java.util.Map.of("email", error.getEmail())).build());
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
