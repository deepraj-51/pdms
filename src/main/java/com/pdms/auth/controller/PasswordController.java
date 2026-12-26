package com.pdms.auth.controller;

import io.swagger.v3.oas.annotations.Operation;

import com.pdms.auth.dto.PasswordRequests;
import com.pdms.auth.service.PasswordService;
import com.pdms.auth.service.RecoveryMail;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class PasswordController {
    private final PasswordService passwords;
    private final RecoveryMail mail;

    public PasswordController(PasswordService passwords, RecoveryMail mail) {
        this.passwords = passwords;
        this.mail = mail;
    }

    public record Accepted(String message) {}

    @Operation(tags = "Authentication and passwords", summary = "Request password recovery",
            description = "Returns the same acknowledgment for all valid email addresses. Delivery is asynchronous.")
    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Accepted forgot(@Valid @RequestBody PasswordRequests.Forgot request) {
        mail.request(request.email());
        return new Accepted("If an eligible account exists, a password reset link will be sent.");
    }

    @Operation(tags = "Authentication and passwords", summary = "Reset a forgotten password",
            description = "Redeems one recovery token and invalidates prior sessions. Sign in again.")
    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody PasswordRequests.Reset request) {
        passwords.reset(request);
    }

    @Operation(tags = "Authentication and passwords", summary = "Change my password",
            description = "Requires the current password and a different new password. Sign in again after success.")
    @PutMapping("/change-password")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void change(@Valid @RequestBody PasswordRequests.Change request) {
        passwords.change(request);
    }
}
