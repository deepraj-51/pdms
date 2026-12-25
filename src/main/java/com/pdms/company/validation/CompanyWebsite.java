package com.pdms.company.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.net.URI;
import java.net.URISyntaxException;

@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = CompanyWebsite.Validator.class)
public @interface CompanyWebsite {
    String message() default "Website must be an HTTP or HTTPS URL with a host";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<CompanyWebsite, String> {
        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            if (value == null) {
                return true;
            }
            try {
                URI uri = new URI(value);
                return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                        && uri.getHost() != null && uri.getUserInfo() == null && uri.getPort() <= 65535;
            } catch (URISyntaxException ex) {
                return false;
            }
        }
    }
}
