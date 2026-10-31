package com.luyenladau.common.exception;

/** Incorrect attempts must commit while still returning a generic invalid-code response. */
public class InvalidPasswordResetOtpException extends AppException {
    public InvalidPasswordResetOtpException() { super(ErrorCode.INVALID_PASSWORD_RESET_OTP); }
}
