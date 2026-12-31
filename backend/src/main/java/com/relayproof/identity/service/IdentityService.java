package com.relayproof.identity.service;

import com.relayproof.identity.dto.CreateUserRequest;
import com.relayproof.identity.dto.PasswordChangeRequest;
import com.relayproof.identity.dto.UpdateUserRequest;
import com.relayproof.identity.dto.UserResponse;
import com.relayproof.identity.dto.UserCreatedResponse;
import com.relayproof.identity.dto.TeamMemberResponse;
import com.relayproof.activity.service.ActivityService;
import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.entity.Role;
import com.relayproof.identity.repository.AppUserRepository;
import com.relayproof.identity.repository.TeamRepository;
import com.relayproof.identity.security.BcryptPasswordPolicy;
import com.relayproof.identity.security.CustomUserPrincipal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Base64;
import java.util.Map;
import java.util.Locale;
import java.util.List;
import java.util.UUID;

@Service
public class IdentityService {

    private static final Logger log = LoggerFactory.getLogger(IdentityService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final ActivityService activityService;
    private final TeamRepository teamRepository;

    public IdentityService(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            ActivityService activityService,
            TeamRepository teamRepository) {

        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.activityService = activityService;
        this.teamRepository = teamRepository;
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
        activityService.recordAuditEvent(
                user.getTeam().getId(),
                user.getId(),
                "PASSWORD_CHANGED",
                "APP_USER",
                user.getId(),
                Map.of()
        );

        return new CustomUserPrincipal(user);
    }

    @Transactional(readOnly = true)
    public boolean mayUseProtectedApi(UUID userId) {
        java.util.Optional<AppUser> user = appUserRepository.findById(userId);
        Boolean active = user.map(AppUser::isActive).orElse(null);
        Boolean mustChangePassword = user.map(AppUser::isMustChangePassword).orElse(null);
        boolean allowed = Boolean.TRUE.equals(active)
                && Boolean.FALSE.equals(mustChangePassword);

        log.debug(
                "Protected API account eligibility: userId={}, userFound={}, active={}, "
                        + "mustChangePassword={}, allowed={}",
                userId,
                user.isPresent(),
                active,
                mustChangePassword,
                allowed
        );

        return allowed;
    }

    @Transactional(readOnly = true)
    public boolean mayAdministerUsers(UUID userId) {
        return appUserRepository.findById(userId)
                .filter(AppUser::isActive)
                .filter(user -> user.getRole() == Role.ADMIN)
                .filter(user -> !user.isMustChangePassword())
                .isPresent();
    }

    @Transactional(readOnly = true)
    public boolean isActiveAccount(UUID userId) {
        return appUserRepository.findById(userId)
                .filter(AppUser::isActive)
                .isPresent();
    }

    @Transactional
    public void recordLoginSuccess(CustomUserPrincipal principal) {
        AppUser actor = appUserRepository.findById(principal.getId())
                .filter(AppUser::isActive)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authentication required"
                ));
        activityService.recordAuditEvent(
                actor.getTeam().getId(),
                actor.getId(),
                "LOGIN_SUCCEEDED",
                "APP_USER",
                actor.getId(),
                Map.of()
        );
    }

    @Transactional
    public void recordLoginFailure(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        appUserRepository.findByEmailIgnoreCase(email.trim())
                .ifPresent(actor -> activityService.recordAuditEvent(
                        actor.getTeam().getId(),
                        actor.getId(),
                        "LOGIN_FAILED",
                        "APP_USER",
                        actor.getId(),
                        Map.of("reason", "AUTHENTICATION_REJECTED")
                ));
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
            activityService.recordAuditEvent(
                    actor.getTeam().getId(),
                    actor.getId(),
                    "USER_CREATED",
                    "APP_USER",
                    savedUser.getId(),
                    Map.of("role", savedUser.getRole().name())
            );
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

    @Transactional(readOnly = true)
    public Page<UserResponse> listUsers(
            CustomUserPrincipal actorPrincipal,
            Pageable pageable) {
        AppUser actor = requireActiveAdmin(actorPrincipal);
        return appUserRepository
                .findAllByTeam_IdOrderByCreatedAtDesc(actor.getTeam().getId(), pageable)
                .map(UserResponse::from);
    }

    @Transactional(readOnly = true)
    public List<TeamMemberResponse> listActiveTeamMembers(
            CustomUserPrincipal principal) {
        AppUser actor = appUserRepository.findById(principal.getId())
                .filter(AppUser::isActive)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authentication required"
                ));
        return appUserRepository
                .findAllByTeam_IdAndActiveTrueOrderByFullNameAsc(
                        actor.getTeam().getId())
                .stream()
                .map(TeamMemberResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserResponse getUser(
            CustomUserPrincipal actorPrincipal,
            UUID userId) {
        AppUser actor = requireActiveAdmin(actorPrincipal);
        return findTeamUser(actor, userId)
                .map(UserResponse::from)
                .orElseThrow(this::notFound);
    }

    @Transactional
    public UserResponse updateUser(
            CustomUserPrincipal actorPrincipal,
            UUID userId,
            UpdateUserRequest request) {
        AppUser actor = requireActiveAdmin(actorPrincipal);
        teamRepository.findByIdForUpdate(actor.getTeam().getId())
                .orElseThrow(this::notFound);
        AppUser target = findTeamUser(actor, userId)
                .orElseThrow(this::notFound);

        if (request.fullName() == null
                && request.role() == null
                && request.active() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "At least one user field must be supplied"
            );
        }

        if (request.fullName() != null) {
            String fullName = request.fullName().trim();
            if (fullName.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Full name must not be blank"
                );
            }
            target.setFullName(fullName);
        }

        Role resultingRole = request.role() == null
                ? target.getRole()
                : request.role();
        boolean resultingActive = request.active() == null
                ? target.isActive()
                : request.active();

        if (target.getId().equals(actor.getId()) && !resultingActive) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Administrators cannot deactivate their own account"
            );
        }

        if (target.getRole() == Role.ADMIN
                && target.isActive()
                && (resultingRole != Role.ADMIN || !resultingActive)
                && appUserRepository.countByTeam_IdAndRoleAndActiveTrue(
                        actor.getTeam().getId(),
                        Role.ADMIN
                ) <= 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The team must retain at least one active administrator"
            );
        }

        target.setRole(resultingRole);
        target.setActive(resultingActive);
        AppUser savedUser = appUserRepository.saveAndFlush(target);
        activityService.recordAuditEvent(
                actor.getTeam().getId(),
                actor.getId(),
                "USER_UPDATED",
                "APP_USER",
                savedUser.getId(),
                Map.of(
                        "role", savedUser.getRole().name(),
                        "active", savedUser.isActive()
                )
        );
        return UserResponse.from(savedUser);
    }

    private AppUser requireActiveAdmin(CustomUserPrincipal principal) {
        return appUserRepository.findById(principal.getId())
                .filter(AppUser::isActive)
                .filter(user -> user.getRole() == Role.ADMIN)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Administrator permission required"
                ));
    }

    private java.util.Optional<AppUser> findTeamUser(AppUser actor, UUID userId) {
        return appUserRepository.findByIdAndTeam_Id(
                userId,
                actor.getTeam().getId()
        );
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "User not found"
        );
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