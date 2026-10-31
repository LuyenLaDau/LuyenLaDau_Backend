package com.luyenladau.common.validation;
import jakarta.validation.*;
import java.lang.annotation.*;
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT}) @Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy=PasswordValidator.class)
public @interface ValidPassword {
    String message() default "Mật khẩu phải từ 8 đến 64 ký tự, gồm chữ hoa, chữ thường và số. Nếu dùng ký tự có dấu, hãy chọn mật khẩu ngắn hơn.";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
