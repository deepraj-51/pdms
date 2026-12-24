package com.pdms.auth.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target(FIELD)
@Retention(RUNTIME)
@Constraint(validatedBy = SetupPassword.Validator.class)
public @interface SetupPassword {

    String message() default "Password must contain at least 12 characters and at most 72 UTF-8 bytes";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<SetupPassword, String> {
        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            if (value == null) {
                return true; // @NotBlank handles missing values.
            }
            return value.length() <= 72
                    && value.codePointCount(0, value.length()) >= 12
                    && StandardCharsets.UTF_8.newEncoder().canEncode(value)
                    && value.getBytes(StandardCharsets.UTF_8).length <= 72;
        }
    }
}
