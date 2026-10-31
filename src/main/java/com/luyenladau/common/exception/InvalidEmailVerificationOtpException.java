package com.luyenladau.common.exception;

public class InvalidEmailVerificationOtpException extends AppException {
    public InvalidEmailVerificationOtpException() { super(ErrorCode.INVALID_EMAIL_VERIFICATION_OTP); }
}
