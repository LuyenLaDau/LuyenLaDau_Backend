package com.luyenladau.common.validation;
import jakarta.validation.*;
import java.lang.annotation.*;
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT}) @Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy=PasswordValidator.class)
public @interface ValidPassword {
    String message() default "Mật khẩu phải từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường và một chữ số.";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
