package com.luyenladau.common.exception;

/** Carries the account email only after password authentication has succeeded. */
public class EmailVerificationRequiredException extends AppException {
    private final String email;

    public EmailVerificationRequiredException(String email) {
        super(ErrorCode.EMAIL_VERIFICATION_REQUIRED);
        this.email = email;
    }

    public String getEmail() {
        return email;
    }
}
