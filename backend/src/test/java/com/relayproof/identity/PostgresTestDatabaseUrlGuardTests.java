package com.relayproof.identity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PostgresTestDatabaseUrlGuardTests {

    private static final String DEVELOPMENT_URL =
            "jdbc:postgresql://localhost:5432/relayproof";
    private static final String TEST_URL =
            "jdbc:postgresql://localhost:5432/relayproof_test";

    @Test
    void acceptsADistinctPostgresDatabaseWithTestSuffix() {
        assertEquals(
                TEST_URL,
                PostgresTestDatabaseUrlGuard.requireIsolatedTestUrl(
                        TEST_URL,
                        DEVELOPMENT_URL
                )
        );
    }

    @Test
    void rejectsTheNormalDevelopmentDatabase() {
        assertThrows(
                IllegalStateException.class,
                () -> PostgresTestDatabaseUrlGuard.requireIsolatedTestUrl(
                        DEVELOPMENT_URL,
                        DEVELOPMENT_URL
                )
        );
    }

    @Test
    void rejectsTheSameDatabaseEvenWhenHostAndQueryDiffer() {
        String testUrl =
                "jdbc:postgresql://127.0.0.1:5433/relayproof_test?currentSchema=isolated";
        String applicationUrl =
                "jdbc:postgresql://localhost:5432/RELAYPROOF_TEST";

        assertThrows(
                IllegalStateException.class,
                () -> PostgresTestDatabaseUrlGuard.requireIsolatedTestUrl(
                        testUrl,
                        applicationUrl
                )
        );
    }

    @Test
    void rejectsNamesThatOnlyContainTheWordTest() {
        assertThrows(
                IllegalStateException.class,
                () -> PostgresTestDatabaseUrlGuard.requireIsolatedTestUrl(
                        "jdbc:postgresql://localhost:5432/relayproof_testing",
                        DEVELOPMENT_URL
                )
        );
    }

    @Test
    void rejectsNonPostgresAndMultiHostUrls() {
        assertThrows(
                IllegalArgumentException.class,
                () -> PostgresTestDatabaseUrlGuard.requireIsolatedTestUrl(
                        "jdbc:mysql://localhost:3306/relayproof_test",
                        DEVELOPMENT_URL
                )
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> PostgresTestDatabaseUrlGuard.requireIsolatedTestUrl(
                        "jdbc:postgresql://db1,db2/relayproof_test",
                        DEVELOPMENT_URL
                )
        );
    }

    @Test
    void rejectsCredentialsEmbeddedInTestUrl() {
        assertThrows(
                IllegalArgumentException.class,
                () -> PostgresTestDatabaseUrlGuard.requireIsolatedTestUrl(
                        "jdbc:postgresql://user:secret@localhost/relayproof_test",
                        DEVELOPMENT_URL
                )
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> PostgresTestDatabaseUrlGuard.requireIsolatedTestUrl(
                        "jdbc:postgresql://localhost/relayproof_test?user=tester&password=secret",
                        DEVELOPMENT_URL
                )
        );
    }

    @Test
    void rejectsInvalidApplicationDatabaseUrls() {
        assertThrows(
                IllegalArgumentException.class,
                () -> PostgresTestDatabaseUrlGuard.requireIsolatedTestUrl(
                        TEST_URL,
                        "not-a-postgres-url"
                )
        );
    }
}
