package com.luyenladau.common.validation;
import jakarta.validation.*;
import java.nio.charset.StandardCharsets;
public class PasswordValidator implements ConstraintValidator<ValidPassword, String> {
    @Override public boolean isValid(String value, ConstraintValidatorContext context) {
        return value != null && value.length() >= 8 && value.length() <= 64 && value.getBytes(StandardCharsets.UTF_8).length <= 72
                && value.matches("(?s)^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).+$");
    }
}
