package com.pdms.auth.controller;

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

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Accepted forgot(@Valid @RequestBody PasswordRequests.Forgot request) {
        mail.request(request.email());
        return new Accepted("If an eligible account exists, a password reset link will be sent.");
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody PasswordRequests.Reset request) {
        passwords.reset(request);
    }

    @PutMapping("/change-password")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void change(@Valid @RequestBody PasswordRequests.Change request) {
        passwords.change(request);
    }
}
