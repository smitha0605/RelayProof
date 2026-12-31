package com.relayproof.config;

import com.relayproof.identity.security.CustomUserPrincipal;
import jakarta.servlet.DispatcherType;
import com.relayproof.identity.service.IdentityService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

import java.util.List;

@Configuration
public class SecurityConfiguration {

    private static final Logger log =
            LoggerFactory.getLogger(SecurityConfiguration.class);

    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    SessionAuthenticationStrategy sessionAuthenticationStrategy(
            CsrfTokenRepository csrfTokenRepository) {
        return new CompositeSessionAuthenticationStrategy(List.of(
                new ChangeSessionIdAuthenticationStrategy(),
                new CsrfAuthenticationStrategy(csrfTokenRepository)
        ));
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            CsrfTokenRepository csrfTokenRepository,
            SecurityContextRepository securityContextRepository,
            IdentityService identityService) throws Exception {

        return http
                .authorizeHttpRequests(authorize -> authorize
                        // Otherwise denyAll() also applies to the internal /error
                        // dispatch and hides the original status code.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()

                        .requestMatchers(
                                "/api/v1/health",
                                "/api/v1/auth/csrf",
                                "/api/v1/auth/login"
                        ).permitAll()

                        .requestMatchers(
                                "/api/v1/auth/logout"
                        ).authenticated()

                        .requestMatchers(
                                "/api/v1/auth/me",
                                "/api/v1/auth/password"
                        ).access(activeAccount(identityService))

                        .requestMatchers(
                                "/api/v1/users",
                                "/api/v1/users/**"
                        ).access(administratorWithChangedPassword(identityService))

                        .requestMatchers("/api/v1/admin/**")
                        .access(administratorWithChangedPassword(identityService))

                        .requestMatchers(
                                "/api/v1/handoffs/**",
                                "/api/v1/evidence/**",
                                "/api/v1/team-members",
                                "/api/v1/dashboard",
                                "/api/v1/dashboard/**"
                        ).access(authenticatedWithChangedPassword(identityService))

                        .requestMatchers("/api/v1/incidents/**")
                        .access(authenticatedWithChangedPassword(identityService))

                        .anyRequest().denyAll()
                )
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository))
                .securityContext(context -> context
                        .securityContextRepository(securityContextRepository))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(fixation -> fixation.changeSessionId())
                )
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(exceptionHandling -> exceptionHandling
                        .authenticationEntryPoint(
                                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .build();
    }

    private AuthorizationManager<RequestAuthorizationContext> activeAccount(
            IdentityService identityService) {
        return (authentication, context) -> {
            Authentication current = authentication.get();
            return new AuthorizationDecision(
                    hasAuthenticatedPrincipal(current)
                            && current.getPrincipal() instanceof CustomUserPrincipal principal
                            && identityService.isActiveAccount(principal.getId())
            );
        };
    }

    private AuthorizationManager<RequestAuthorizationContext>
    authenticatedWithChangedPassword(IdentityService identityService) {
        return (authentication, context) -> {
            Authentication current = authentication.get();
            boolean authenticatedPrincipal = hasAuthenticatedPrincipal(current);
            boolean isAuthenticated = current != null && current.isAuthenticated();
            boolean customPrincipal = current != null
                    && current.getPrincipal() instanceof CustomUserPrincipal;
            CustomUserPrincipal principal = customPrincipal
                    ? (CustomUserPrincipal) current.getPrincipal()
                    : null;
            boolean authorized = authenticatedPrincipal
                    && customPrincipal
                    && identityService.mayUseProtectedApi(principal.getId());

            log.debug(
                    "Protected API authorization: authenticationPresent={}, authenticated={}, "
                            + "customPrincipal={}, userId={}, decision={}",
                    current != null,
                    isAuthenticated,
                    customPrincipal,
                    principal == null ? null : principal.getId(),
                    authorized
            );

            return new AuthorizationDecision(authorized);
        };
    }

    private AuthorizationManager<RequestAuthorizationContext>
    administratorWithChangedPassword(IdentityService identityService) {
        return (authentication, context) -> {
            Authentication current = authentication.get();
            return new AuthorizationDecision(
                    hasAuthenticatedPrincipal(current)
                            && current.getPrincipal() instanceof CustomUserPrincipal principal
                            && identityService.mayAdministerUsers(principal.getId())
            );
        };
    }

    private boolean hasAuthenticatedPrincipal(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}