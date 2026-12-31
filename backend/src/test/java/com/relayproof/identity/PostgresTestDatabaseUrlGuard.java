package com.relayproof.identity;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

final class PostgresTestDatabaseUrlGuard {

    private static final String JDBC_PREFIX = "jdbc:postgresql://";
    private static final Pattern SAFE_DATABASE_NAME =
            Pattern.compile("[A-Za-z0-9_$-]+");

    private PostgresTestDatabaseUrlGuard() {
    }

    static String requireIsolatedTestUrl(
            String testDatabaseUrl,
            String applicationDatabaseUrl) {
        DatabaseTarget testTarget = parse(testDatabaseUrl, true);
        DatabaseTarget applicationTarget = parse(applicationDatabaseUrl, false);

        String normalizedTestName =
                testTarget.databaseName().toLowerCase(Locale.ROOT);
        String normalizedApplicationName =
                applicationTarget.databaseName().toLowerCase(Locale.ROOT);

        if (!isTestDatabaseName(normalizedTestName)) {
            throw new IllegalStateException(
                    "The PostgreSQL integration-test database name must end in '_test' or '-test'."
            );
        }

        if (normalizedTestName.equals(normalizedApplicationName)) {
            throw new IllegalStateException(
                    "The PostgreSQL integration-test database must have a different name from the application database."
            );
        }

        return testDatabaseUrl;
    }

    private static DatabaseTarget parse(String jdbcUrl, boolean rejectUserInfo) {
        if (jdbcUrl == null
                || !jdbcUrl.regionMatches(true, 0, JDBC_PREFIX, 0, JDBC_PREFIX.length())) {
            throw invalidUrl();
        }

        URI uri;
        try {
            uri = URI.create(jdbcUrl.substring("jdbc:".length()));
        } catch (IllegalArgumentException exception) {
            throw invalidUrl();
        }

        int port = uri.getPort();
        String rawPath = uri.getRawPath();
        String path = uri.getPath();

        if (!"postgresql".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null
                || uri.getHost().isBlank()
                || port == 0
                || port > 65_535
                || uri.getRawFragment() != null
                || (rejectUserInfo
                        && (uri.getRawUserInfo() != null || hasCredentialQueryParameter(uri)))
                || rawPath == null
                || !rawPath.startsWith("/")
                || rawPath.length() < 2
                || rawPath.substring(1).contains("/")
                || path == null
                || path.length() < 2) {
            throw invalidUrl();
        }

        String databaseName = path.substring(1);
        if (!SAFE_DATABASE_NAME.matcher(databaseName).matches()) {
            throw invalidUrl();
        }

        return new DatabaseTarget(databaseName);
    }

    private static boolean hasCredentialQueryParameter(URI uri) {
        String query = uri.getRawQuery();
        if (query == null) {
            return false;
        }

        for (String parameter : query.split("[&;]")) {
            int separator = parameter.indexOf('=');
            String rawName = separator < 0
                    ? parameter
                    : parameter.substring(0, separator);
            String name;
            try {
                name = URLDecoder.decode(rawName, StandardCharsets.UTF_8);
            } catch (IllegalArgumentException exception) {
                return true;
            }

            if ("user".equalsIgnoreCase(name)
                    || "password".equalsIgnoreCase(name)
                    || "sslpassword".equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isTestDatabaseName(String databaseName) {
        return databaseName.equals("test")
                || databaseName.endsWith("_test")
                || databaseName.endsWith("-test");
    }

    private static IllegalArgumentException invalidUrl() {
        return new IllegalArgumentException(
                "A valid single-host PostgreSQL JDBC URL is required."
        );
    }

    private record DatabaseTarget(String databaseName) {
    }
}
