package com.luyenladau.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
public enum ErrorCode {
    // General
    UNCATEGORIZED_EXCEPTION(9999, "Uncategorized error", HttpStatus.INTERNAL_SERVER_ERROR),
    INVALID_REQUEST(1000, "Invalid request", HttpStatus.BAD_REQUEST),

    // Authentication
    UNAUTHORIZED(1001, "User unauthorized", HttpStatus.UNAUTHORIZED),
    USER_ALREADY_EXISTS(1002, "User already exists", HttpStatus.CONFLICT),
    USER_NOT_FOUND(1003, "User not found", HttpStatus.NOT_FOUND),
    INVALID_CREDENTIALS(1004, "Invalid email or password", HttpStatus.UNAUTHORIZED),
    INVALID_TOKEN(1005, "Invalid or expired token", HttpStatus.UNAUTHORIZED),
    REFRESH_TOKEN_EXPIRED(1006, "Refresh token has expired", HttpStatus.UNAUTHORIZED),
    REFRESH_TOKEN_NOT_FOUND(1007, "Refresh token not found", HttpStatus.UNAUTHORIZED),
    GOOGLE_AUTH_FAILED(1008, "Google authentication failed", HttpStatus.UNAUTHORIZED),
    EMAIL_ALREADY_EXISTS(1009, "Email already registered", HttpStatus.CONFLICT),
    USERNAME_ALREADY_EXISTS(1010, "Username already taken", HttpStatus.CONFLICT),
    ACCOUNT_GOOGLE_ONLY(1011, "This account uses Google login. Please sign in with Google.", HttpStatus.CONFLICT),
    EMAIL_REGISTERED_WITH_GOOGLE(1012, "This email is already registered via Google. Please sign in with Google or use a different email.", HttpStatus.CONFLICT),

    // Authorization
    ACCESS_DENIED(1100, "You do not have permission to access this resource", HttpStatus.FORBIDDEN),

    // Code Execution
    SUBMISSION_NOT_FOUND(2001, "Submission not found", HttpStatus.NOT_FOUND),
    UNSUPPORTED_LANGUAGE(2002, "Unsupported programming language", HttpStatus.BAD_REQUEST),
    CODE_TOO_LONG(2003, "Code exceeds maximum allowed length", HttpStatus.BAD_REQUEST),
    RATE_LIMIT_EXCEEDED(2004, "Rate limit exceeded. Please try again later", HttpStatus.TOO_MANY_REQUESTS),
    EXECUTION_FAILED(2005, "Code execution failed unexpectedly", HttpStatus.INTERNAL_SERVER_ERROR),
    PROBLEM_NOT_FOUND(2006, "Problem not found", HttpStatus.NOT_FOUND),
    NO_TEST_CASES(2007, "No test cases found for this problem", HttpStatus.BAD_REQUEST),
    INVALID_TIME_LIMIT(2008, "Time limit exceeds the configured execution engine range", HttpStatus.BAD_REQUEST),

    // Admin
    CANNOT_DELETE_SELF(1200, "Cannot delete your own account", HttpStatus.BAD_REQUEST),
    CANNOT_CHANGE_OWN_ROLE(1201, "Cannot change your own role", HttpStatus.BAD_REQUEST),

    PROBLEM_CODE_ALREADY_EXISTS(1202, "Problem code already exists", HttpStatus.CONFLICT),
    INVALID_DIFFICULTY(1203, "Invalid difficulty value", HttpStatus.BAD_REQUEST),

    // Interview
    INTERVIEW_FEEDBACK_NOT_FOUND(3001, "Interview feedback not found", HttpStatus.NOT_FOUND),

    // Question Bank
    QUESTION_NOT_FOUND(4001, "Question not found", HttpStatus.NOT_FOUND),
    ;

    ErrorCode(int code, String message, HttpStatusCode statusCode) {
        this.code = code;
        this.message = message;
        this.statusCode = statusCode;
    }

    private final int code;
    private final String message;
    private final HttpStatusCode statusCode;
}
