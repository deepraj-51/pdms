
package com.pdms.auth.controller;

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

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request
    ) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/invitations/{userId}")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ResponseEntity<Void> createInvitation(@PathVariable Long userId) {
        invitationDelivery.sendInvitation(userId);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PostMapping("/setup-password")
    public ResponseEntity<Void> setupPassword(@Valid @RequestBody SetupPasswordRequest request) {
        passwordSetupService.setupPassword(request);
        return ResponseEntity.noContent().build();
    }
}
