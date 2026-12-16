package com.relayproof.identity.bootstrap;

import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.entity.Role;
import com.relayproof.identity.entity.Team;
import com.relayproof.identity.repository.AppUserRepository;
import com.relayproof.identity.repository.TeamRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class InitialAdminBootstrapService {

    private static final int LOCK_NAMESPACE = 1_380_992_089;
    private static final int LOCK_ID = 1;

    private final JdbcTemplate jdbcTemplate;
    private final AppUserRepository appUserRepository;
    private final TeamRepository teamRepository;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;

    public InitialAdminBootstrapService(
            JdbcTemplate jdbcTemplate,
            AppUserRepository appUserRepository,
            TeamRepository teamRepository,
            PasswordEncoder passwordEncoder,
            Validator validator) {
        this.jdbcTemplate = jdbcTemplate;
        this.appUserRepository = appUserRepository;
        this.teamRepository = teamRepository;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
    }

    @Transactional
    public boolean createInitialAdmin(InitialAdminBootstrapProperties properties) {
        if (!properties.isEnabled()) {
            return false;
        }

        acquireBootstrapLock();

        if (appUserRepository.existsByRole(Role.ADMIN)) {
            return false;
        }

        validate(properties);

        if (appUserRepository.count() > 0) {
            throw new IllegalStateException(
                    "Initial administrator bootstrap refused because accounts already exist."
            );
        }

        String password = properties.getAdminPassword();
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException(
                    "Initial administrator bootstrap password exceeds the supported length."
            );
        }

        List<Team> teams = teamRepository.findAll();
        if (teams.size() > 1) {
            throw new IllegalStateException(
                    "Initial administrator bootstrap requires zero or one existing team."
            );
        }

        Team team = teams.isEmpty()
                ? teamRepository.save(new Team(properties.getTeamName().trim()))
                : teams.get(0);

        AppUser admin = new AppUser(
                team,
                properties.getAdminFullName().trim(),
                normalizeEmail(properties.getAdminEmail()),
                passwordEncoder.encode(password),
                Role.ADMIN
        );
        admin.setMustChangePassword(true);
        appUserRepository.saveAndFlush(admin);

        return true;
    }

    private void validate(InitialAdminBootstrapProperties properties) {
        if (properties.getAdminEmail() != null) {
            properties.setAdminEmail(normalizeEmail(properties.getAdminEmail()));
        }

        Set<ConstraintViolation<InitialAdminBootstrapProperties>> violations =
                validator.validate(properties);

        if (!violations.isEmpty()) {
            throw new IllegalStateException(
                    "Initial administrator bootstrap configuration is incomplete or invalid."
            );
        }

        if (properties.getAdminPassword()
                .getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException(
                    "Initial administrator bootstrap password exceeds the supported length."
            );
        }
    }

    private void acquireBootstrapLock() {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT pg_advisory_xact_lock(?, ?)")) {
                statement.setInt(1, LOCK_NAMESPACE);
                statement.setInt(2, LOCK_ID);
                statement.execute();
            }
            return null;
        });
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
