package com.relayproof.identity.controller;

import com.relayproof.identity.dto.CreateUserRequest;
import com.relayproof.identity.dto.UpdateUserRequest;
import com.relayproof.identity.dto.UserResponse;
import com.relayproof.identity.dto.UserCreatedResponse;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.identity.service.IdentityService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final IdentityService identityService;

    public UserController(IdentityService identityService) {
        this.identityService = identityService;
    }

    @GetMapping
    public Page<UserResponse> listUsers(
            Authentication authentication,
            Pageable pageable) {
        return identityService.listUsers(
                (CustomUserPrincipal) authentication.getPrincipal(),
                pageable
        );
    }

    @GetMapping("/{userId}")
    public UserResponse getUser(
            @PathVariable UUID userId,
            Authentication authentication) {
        return identityService.getUser(
                (CustomUserPrincipal) authentication.getPrincipal(),
                userId
        );
    }

    @PostMapping
    public ResponseEntity<UserCreatedResponse> createUser(
            @Valid @RequestBody CreateUserRequest request,
            Authentication authentication) {
        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(identityService.createAccount(principal, request));
    }

    @PatchMapping("/{userId}")
    public UserResponse updateUser(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserRequest request,
            Authentication authentication) {
        return identityService.updateUser(
                (CustomUserPrincipal) authentication.getPrincipal(),
                userId,
                request
        );
    }
}
