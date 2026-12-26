package com.digitalwallet.wallet;

import java.util.Map;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * PostgreSQL prepared by the same init script as Compose, so tests run with the same two accounts
 * and privileges as a real deployment.
 */
@TestConfiguration(proxyBeanMethods = false)
public class WalletDatabase {

    private static final String INIT_SCRIPT = "01-create-databases.sh";

    private static final Map<String, String> ACCOUNTS =
            Map.of(
                    "WALLET_DB_USER", "wallet_app",
                    "WALLET_DB_PASSWORD", "test-app",
                    "WALLET_DB_OWNER", "wallet_owner",
                    "WALLET_DB_OWNER_PASSWORD", "test-owner");

    @Bean
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18-alpine")
                .withEnv(ACCOUNTS)
                .withCopyFileToContainer(
                        MountableFile.forHostPath("../../deploy/compose/postgres/" + INIT_SCRIPT),
                        "/docker-entrypoint-initdb.d/" + INIT_SCRIPT);
    }

    @Bean
    DynamicPropertyRegistrar walletDatabaseProperties(PostgreSQLContainer postgres) {
        return registry -> {
            ACCOUNTS.forEach((name, value) -> registry.add(name, () -> value));
            registry.add("WALLET_DB_URL", () -> walletUrl(postgres));
        };
    }

    private static String walletUrl(PostgreSQLContainer postgres) {
        return "jdbc:postgresql://%s:%d/wallet_db"
                .formatted(
                        postgres.getHost(),
                        postgres.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT));
    }
}
