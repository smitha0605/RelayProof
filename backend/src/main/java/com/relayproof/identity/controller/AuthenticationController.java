package com.relayproof.identity.controller;

import com.relayproof.identity.dto.AuthenticationResponse;
import com.relayproof.identity.dto.LoginRequest;
import com.relayproof.identity.dto.PasswordChangeRequest;
import com.relayproof.identity.security.BcryptPasswordPolicy;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.identity.security.LoginAttemptLimiter;
import com.relayproof.identity.service.IdentityService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthenticationController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final IdentityService identityService;
    private final LoginAttemptLimiter loginAttemptLimiter;

    private final SecurityContextHolderStrategy contextHolderStrategy =
            SecurityContextHolder.getContextHolderStrategy();

    public AuthenticationController(
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            IdentityService identityService,
            LoginAttemptLimiter loginAttemptLimiter) {

        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.identityService = identityService;
        this.loginAttemptLimiter = loginAttemptLimiter;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken csrfToken) {
        return Map.of(
                "headerName", csrfToken.getHeaderName(),
                "parameterName", csrfToken.getParameterName(),
                "token", csrfToken.getToken()
        );
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        String address = httpRequest.getRemoteAddr();
        if (loginAttemptLimiter.isBlocked(request.email(), address)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(ProblemDetail.forStatusAndDetail(
                            HttpStatus.TOO_MANY_REQUESTS,
                            "Too many failed sign-in attempts. Try again in 15 minutes."
                    ));
        }
        if (!BcryptPasswordPolicy.supports(request.password())) {
            identityService.recordLoginFailure(request.email());
            loginAttemptLimiter.recordFailure(request.email(), address);
            return invalidCredentials();
        }

        Authentication authentication;

        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(
                            request.email().trim().toLowerCase(Locale.ROOT),
                            request.password()
                    )
            );
        } catch (AuthenticationException exception) {
            identityService.recordLoginFailure(request.email());
            loginAttemptLimiter.recordFailure(request.email(), address);
            return invalidCredentials();
        }

        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();
        identityService.recordLoginSuccess(principal);
        loginAttemptLimiter.recordSuccess(request.email(), address);

        sessionAuthenticationStrategy.onAuthentication(
                authentication,
                httpRequest,
                httpResponse
        );

        SecurityContext context = contextHolderStrategy.createEmptyContext();
        context.setAuthentication(authentication);
        contextHolderStrategy.setContext(context);

        securityContextRepository.saveContext(
                context,
                httpRequest,
                httpResponse
        );

        return ResponseEntity.ok(AuthenticationResponse.from(principal));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            HttpServletRequest request,
            HttpServletResponse response) {

        contextHolderStrategy.clearContext();

        HttpSession session = request.getSession(false);

        if (session != null) {
            session.invalidate();
        }

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public AuthenticationResponse currentUser(Authentication authentication) {

        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();

        return AuthenticationResponse.from(principal);
    }

    @PostMapping("/password")
    public AuthenticationResponse changePassword(
            @Valid @RequestBody PasswordChangeRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();

        CustomUserPrincipal updatedPrincipal =
                identityService.changePassword(principal, request);

        Authentication updatedAuthentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        updatedPrincipal,
                        null,
                        updatedPrincipal.getAuthorities()
                );

        SecurityContext context = contextHolderStrategy.createEmptyContext();
        context.setAuthentication(updatedAuthentication);
        contextHolderStrategy.setContext(context);

        securityContextRepository.saveContext(
                context,
                httpRequest,
                httpResponse
        );

        return AuthenticationResponse.from(updatedPrincipal);
    }

    private ResponseEntity<ProblemDetail> invalidCredentials() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ProblemDetail.forStatusAndDetail(
                        HttpStatus.UNAUTHORIZED,
                        "Invalid email or password"
                ));
    }
}
