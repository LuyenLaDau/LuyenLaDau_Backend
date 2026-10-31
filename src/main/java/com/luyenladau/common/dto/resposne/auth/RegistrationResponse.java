package com.luyenladau.common.dto.resposne.auth;

/** Registration does not establish an authenticated session. */
public record RegistrationResponse(String email, boolean verificationRequired) {}
