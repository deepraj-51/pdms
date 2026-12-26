
package com.pdms.auth.controller;

import io.swagger.v3.oas.annotations.Operation;

import com.pdms.auth.dto.LoginRequest;
import com.pdms.auth.dto.LoginResponse;
import com.pdms.auth.dto.SetupPasswordRequest;
import com.pdms.auth.service.AuthService;
import com.pdms.auth.service.InvitationDeliveryService;
import com.pdms.auth.service.PasswordSetupService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final InvitationDeliveryService invitationDelivery;
    private final PasswordSetupService passwordSetupService;

    public AuthController(AuthService authService, InvitationDeliveryService invitationDelivery,
                          PasswordSetupService passwordSetupService) {
        this.authService = authService;
        this.invitationDelivery = invitationDelivery;
        this.passwordSetupService = passwordSetupService;
    }

    @Operation(tags = "Authentication and passwords", summary = "Log in with email and password",
            description = "Copy accessToken into Authorize without the Bearer prefix. Tokens expire in 15 minutes.")
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request
    ) {
        return ResponseEntity.ok(authService.login(request));
    }

    @Operation(tags = "Invitations and onboarding", summary = "Send a one-time setup invitation",
            description = "Requires an active account with profileConfigured=true and no password. Replaces any outstanding invitation.")
    @PostMapping("/invitations/{userId}")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ResponseEntity<Void> createInvitation(@PathVariable Long userId) {
        invitationDelivery.sendInvitation(userId);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @Operation(tags = "Invitations and onboarding", summary = "Set an initial password",
            description = "Use the latest unused invitation token. Password recovery tokens are separate.")
    @PostMapping("/setup-password")
    public ResponseEntity<Void> setupPassword(@Valid @RequestBody SetupPasswordRequest request) {
        passwordSetupService.setupPassword(request);
        return ResponseEntity.noContent().build();
    }
}
