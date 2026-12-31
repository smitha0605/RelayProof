package com.relayproof.identity.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "relayproof.bootstrap",
        name = "enabled",
        havingValue = "true"
)
public class InitialAdminBootstrap implements ApplicationRunner {

    private static final Logger logger =
            LoggerFactory.getLogger(InitialAdminBootstrap.class);

    private final InitialAdminBootstrapProperties properties;
    private final InitialAdminBootstrapService bootstrapService;

    public InitialAdminBootstrap(
            InitialAdminBootstrapProperties properties,
            InitialAdminBootstrapService bootstrapService) {
        this.properties = properties;
        this.bootstrapService = bootstrapService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            boolean created = bootstrapService.createInitialAdmin(properties);

            if (created) {
                logger.info("Initial administrator bootstrap completed.");
            } else {
                logger.info("Initial administrator already exists; bootstrap was skipped.");
            }
        } finally {
            properties.setAdminPassword(null);
        }
    }
}
