package com.relayproof.identity.service;

import com.relayproof.identity.dto.CreateUserRequest;
import com.relayproof.identity.dto.PasswordChangeRequest;
import com.relayproof.identity.dto.UserCreatedResponse;
import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.entity.Role;
import com.relayproof.identity.repository.AppUserRepository;
import com.relayproof.identity.security.BcryptPasswordPolicy;
import com.relayproof.identity.security.CustomUserPrincipal;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Base64;
import java.util.Locale;

@Service
public class IdentityService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;

    public IdentityService(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder) {

        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public CustomUserPrincipal changePassword(
            CustomUserPrincipal principal,
            PasswordChangeRequest request) {

        if (!BcryptPasswordPolicy.supports(request.currentPassword())
                || !BcryptPasswordPolicy.supports(request.newPassword())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password exceeds the supported length"
            );
        }

        AppUser user = appUserRepository.findById(principal.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authentication required"
                ));

        if (!user.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required"
            );
        }

        if (!passwordEncoder.matches(
                request.currentPassword(),
                user.getPasswordHash())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Current password is incorrect"
            );
        }

        if (passwordEncoder.matches(
                request.newPassword(),
                user.getPasswordHash())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "New password must differ from the current password"
            );
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);

        return new CustomUserPrincipal(user);
    }

    @Transactional
    public UserCreatedResponse createAccount(
            CustomUserPrincipal actorPrincipal,
            CreateUserRequest request) {
        AppUser actor = appUserRepository.findById(actorPrincipal.getId())
                .filter(AppUser::isActive)
                .filter(user -> user.getRole() == Role.ADMIN)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Administrator permission required"
                ));

        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String fullName = request.fullName().trim();

        if (appUserRepository.existsByEmailIgnoreCase(email)) {
            throw duplicateEmail();
        }

        String temporaryPassword = request.temporaryPassword() == null
                ? generateTemporaryPassword()
                : request.temporaryPassword();

        if (temporaryPassword.length() < 12
                || !BcryptPasswordPolicy.supports(temporaryPassword)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Temporary password must be at least 12 characters and no more than 72 UTF-8 bytes"
            );
        }

        AppUser user = new AppUser(
                actor.getTeam(),
                fullName,
                email,
                passwordEncoder.encode(temporaryPassword),
                request.role()
        );
        user.setMustChangePassword(true);

        try {
            AppUser savedUser = appUserRepository.saveAndFlush(user);
            return new UserCreatedResponse(
                    savedUser.getId(),
                    actor.getTeam().getId(),
                    savedUser.getFullName(),
                    savedUser.getEmail(),
                    savedUser.getRole(),
                    savedUser.isActive(),
                    savedUser.isMustChangePassword(),
                    savedUser.getCreatedAt(),
                    temporaryPassword
            );
        } catch (DataIntegrityViolationException exception) {
            if (isUniqueConstraintViolation(exception)) {
                throw duplicateEmail();
            }
            throw exception;
        }
    }

    private String generateTemporaryPassword() {
        byte[] randomBytes = new byte[24];
        SECURE_RANDOM.nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    private ResponseStatusException duplicateEmail() {
        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                "An account with this email already exists"
        );
    }

    private boolean isUniqueConstraintViolation(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SQLException sqlException
                    && "23505".equals(sqlException.getSQLState())) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}