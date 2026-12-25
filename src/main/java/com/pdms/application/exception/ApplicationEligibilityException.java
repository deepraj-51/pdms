package com.pdms.application.exception;

import com.pdms.eligibility.domain.EligibilityReason;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

import java.util.List;

public class ApplicationEligibilityException extends ErrorResponseException {
    public ApplicationEligibilityException(List<EligibilityReason> reasons) {
        super(HttpStatus.CONFLICT);
        setTitle("Application eligibility failed");
        setDetail("You are not eligible to apply for this drive.");
        getBody().setProperty("reasons", reasons);
    }
}
