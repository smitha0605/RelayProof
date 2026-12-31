package com.relayproof.identity.bootstrap;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(InitialAdminBootstrapProperties.class)
public class InitialAdminBootstrapConfiguration {
}
