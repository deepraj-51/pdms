package com.pdms.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;

import com.pdms.common.dto.PageResponse;
import com.pdms.user.dto.AccountResponse;
import com.pdms.user.dto.AccountSearchRequest;
import com.pdms.user.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@PreAuthorize("hasRole('TPO_ADMIN')")
public class AccountController {
    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @Operation(tags = "Users and accounts", summary = "Filter users by role, status, profile and password setup")
    @GetMapping
    public PageResponse<AccountResponse> list(@Valid @ParameterObject @ModelAttribute AccountSearchRequest request) {
        return accounts.list(request);
    }

    @Operation(tags = "Users and accounts", summary = "Activate or deactivate an account",
            description = "Status changes invalidate existing sessions. Administrators cannot disable themselves or the last usable administrator.")
    @PutMapping("/{id:\\d+}/status")
    public AccountResponse status(@PathVariable Long id, @Valid @RequestBody AccountResponse.Status request) {
        return accounts.status(id, request.active());
    }
}
