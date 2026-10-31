package com.luyenladau.common.dto.request.auth;

import jakarta.validation.constraints.*;

public final class AccountRequests {
    private AccountRequests() {}
    public record Email(@NotBlank(message="Vui lòng nhập email") @jakarta.validation.constraints.Email(message="Email không hợp lệ") @Size(max=255) String email) {}
    public record Token(@NotBlank @Size(min=40, max=128) String token) {}
    public record EmailOtp(@NotBlank(message="Vui lòng nhập email") @jakarta.validation.constraints.Email(message="Email không hợp lệ") @Size(max=255) String email,
            @NotBlank(message="Vui lòng nhập mã OTP") @Pattern(regexp="[0-9]{6}", message="Mã OTP gồm 6 chữ số") String otp) {}
    public record ResetPassword(@NotBlank(message="Vui lòng nhập email") @jakarta.validation.constraints.Email(message="Email không hợp lệ") @Size(max=255) String email,
            @NotBlank(message="Vui lòng nhập mã OTP") @Pattern(regexp="[0-9]{6}", message="Mã OTP gồm 6 chữ số") String otp,
            @com.luyenladau.common.validation.ValidPassword String newPassword) {}
    public record ChangePassword(@Size(max=128) String currentPassword,
            @com.luyenladau.common.validation.ValidPassword String newPassword) {}
    public record Password(@NotBlank @Size(max=128) String currentPassword) {}
    public record Profile(@NotBlank @Size(min=3, max=50, message="Tên đăng nhập phải từ 3 đến 50 ký tự")
            @Pattern(regexp="^[a-zA-Z0-9._-]+$", message="Tên đăng nhập chỉ dùng chữ không dấu, số, dấu chấm, gạch dưới và gạch ngang") String username) {}
}
