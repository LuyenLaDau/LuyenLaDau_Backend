package com.luyenladau.domain.auth.controller;

import com.luyenladau.common.dto.request.auth.*;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.auth.AuthResponse;
import com.luyenladau.domain.auth.service.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController @RequiredArgsConstructor
public class AccountController {
    private final AccountService accounts;
    private final CurrentUserService currentUser;
    private final SessionResponseFactory sessions;

    @PostMapping("/auth/forgot-password")
    public ApiResponse<Void> forgot(@Valid @RequestBody AccountRequests.Email request) {
        accounts.requestPasswordReset(request.email()); return acceptedOtp();
    }
    @PostMapping("/auth/reset-password")
    public ApiResponse<Void> reset(@Valid @RequestBody AccountRequests.ResetPassword request) {
        accounts.resetPassword(request); return message("Đã thiết lập mật khẩu. Vui lòng đăng nhập lại.");
    }
    @PostMapping("/auth/verify-email")
    public ApiResponse<Void> verify(@Valid @RequestBody AccountRequests.EmailOtp request) {
        accounts.verifyEmail(request); return message("Email đã được xác minh. Bạn có thể đăng nhập.");
    }
    @PostMapping("/auth/verification-code")
    public ApiResponse<Void> resendVerification(@Valid @RequestBody AccountRequests.Email request) {
        accounts.requestVerificationCode(request.email()); return acceptedOtp();
    }
    @GetMapping("/account")
    public ApiResponse<AuthResponse> profile() { return result(accounts.profile(currentUser.requireId())); }
    @PatchMapping("/account/profile")
    public ApiResponse<AuthResponse> update(@Valid @RequestBody AccountRequests.Profile request) { return result(accounts.updateProfile(currentUser.requireId(), request)); }
    @PostMapping("/account/password")
    public ResponseEntity<ApiResponse<AuthResponse>> password(@Valid @RequestBody AccountRequests.ChangePassword request, HttpServletRequest httpRequest) {
        return sessions.create(accounts.changePassword(currentUser.requireId(), request), "Đã thiết lập mật khẩu. Phiên đăng nhập hiện tại được duy trì.", httpRequest);
    }
    @PostMapping("/account/password/setup")
    public ApiResponse<Void> setup() { accounts.requestPasswordSetup(currentUser.requireId()); return acceptedOtp(); }
    @PostMapping("/account/email/verification")
    public ApiResponse<Void> verification() { accounts.requestVerification(currentUser.requireId()); return acceptedOtp(); }
    @PostMapping("/account/google")
    public ResponseEntity<ApiResponse<AuthResponse>> link(@Valid @RequestBody GoogleLoginRequest request, HttpServletRequest httpRequest) {
        return sessions.create(accounts.linkGoogle(currentUser.requireId(), request), "Đã liên kết Google.", httpRequest);
    }
    @DeleteMapping("/account/google")
    public ResponseEntity<ApiResponse<AuthResponse>> unlink(@Valid @RequestBody AccountRequests.Password request, HttpServletRequest httpRequest) {
        return sessions.create(accounts.unlinkGoogle(currentUser.requireId(), request), "Đã bỏ liên kết Google.", httpRequest);
    }
    @PostMapping("/account/logout-all")
    public ApiResponse<Void> logoutAll() { accounts.logoutAll(currentUser.requireId()); return message("Đã đăng xuất tất cả các phiên."); }
    private ApiResponse<Void> acceptedOtp() { return message("Yêu cầu đã được tiếp nhận. Nếu email thuộc tài khoản, bạn sẽ nhận được mã OTP. Vui lòng kiểm tra cả thư rác."); }
    private ApiResponse<Void> message(String value) { return ApiResponse.<Void>builder().message(value).build(); }
    private ApiResponse<AuthResponse> result(AuthResponse value) { return ApiResponse.<AuthResponse>builder().result(value).build(); }
}
