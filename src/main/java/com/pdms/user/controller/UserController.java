
package com.pdms.user.controller;

import io.swagger.v3.oas.annotations.Operation;

import com.pdms.common.security.CurrentUserService;
import com.pdms.user.dto.CreateUserRequest;
import com.pdms.user.dto.UserResponse;
import com.pdms.user.service.UserService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import org.springframework.security.core.Authentication;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;
    private final CurrentUserService currentUserService;

    public UserController(
            UserService userService,
            CurrentUserService currentUserService) {
        this.userService = userService;
        this.currentUserService = currentUserService;
    }

    @Operation(tags = "Users and accounts", summary = "Create a user account",
            description = "Link a student or recruiter profile before sending a separate invitation. Administrators need no profile.")
    @PostMapping
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ResponseEntity<UserResponse> createUser(
            @Valid @RequestBody CreateUserRequest request) {

        UserResponse response = userService.createUser(request);

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @Operation(tags = "Users and accounts", summary = "View an account by user ID")
    @GetMapping("/{id:\\d+}")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ResponseEntity<UserResponse> getUserById(
            @PathVariable Long id) {

        UserResponse response = userService.getUserById(id);

        return ResponseEntity.ok(response);
    }

    @Operation(tags = "Users and accounts", summary = "View the signed-in account")
    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<UserResponse> getCurrentUser() {

        String email = currentUserService.getCurrentUserEmail();

        UserResponse response =
                userService.getUserByEmail(email);

        return ResponseEntity.ok(response);
    }
}
