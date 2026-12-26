package com.digitalwallet.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalwallet.wallet.application.port.in.CreateWalletUseCase;
import com.digitalwallet.wallet.application.port.in.TopUpWalletCommand;
import com.digitalwallet.wallet.application.port.in.TopUpWalletUseCase;
import com.digitalwallet.wallet.application.port.out.LedgerAudit;
import com.digitalwallet.wallet.domain.Invariant;
import com.digitalwallet.wallet.domain.Money;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Currency;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.support.JdbcUtils;

/** Puts money into wallets through the real use cases and reads the stored result back. */
@TestComponent
public class WalletFixture {

    public static final Currency VND = Currency.getInstance("VND");

    private final CreateWalletUseCase createWallet;
    private final TopUpWalletUseCase topUpWallet;
    private final LedgerAudit audit;
    private final JdbcClient jdbc;
    private final DataSource ownerDataSource;
    private final JdbcClient ownerJdbc;

    WalletFixture(
            CreateWalletUseCase createWallet,
            TopUpWalletUseCase topUpWallet,
            LedgerAudit audit,
            JdbcClient jdbc,
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.flyway.user}") String owner,
            @Value("${spring.flyway.password}") String ownerPassword) {
        this.createWallet = createWallet;
        this.topUpWallet = topUpWallet;
        this.audit = audit;
        this.jdbc = jdbc;
        this.ownerDataSource = new DriverManagerDataSource(url, owner, ownerPassword);
        this.ownerJdbc = JdbcClient.create(ownerDataSource);
    }

    public static Money vnd(long amount) {
        return new Money(amount, VND);
    }

    /** Creates a user with a wallet and returns the user's id. */
    public UUID userWithBalance(long amount) {
        UUID userId = UUID.randomUUID();
        createWallet.create(userId, VND);
        if (amount > 0) {
            topUpWallet.topUp(new TopUpWalletCommand(UUID.randomUUID(), userId, vnd(amount)));
        }
        return userId;
    }

    public long balanceOf(UUID userId) {
        return jdbc.sql("SELECT available_balance FROM wallets WHERE user_id = :userId")
                .param("userId", userId)
                .query(Long.class)
                .single();
    }

    /** Runs as the schema owner, for what the service's own account may not do. */
    public JdbcClient ownerJdbc() {
        return ownerJdbc;
    }

    public void freeze(UUID userId) {
        ownerJdbc
                .sql("UPDATE wallets SET status = 'FROZEN' WHERE user_id = :userId")
                .param("userId", userId)
                .update();
    }

    /** Keeps the wallet row locked until the returned handle is closed. */
    public Undo lock(UUID userId) throws SQLException {
        Connection connection = ownerDataSource.getConnection();
        connection.setAutoCommit(false);
        JdbcClient.create(new SingleConnectionDataSource(connection, true))
                .sql("SELECT id FROM wallets WHERE user_id = :userId FOR UPDATE")
                .param("userId", userId)
                .query(UUID.class)
                .single();
        return () -> JdbcUtils.closeConnection(connection);
    }

    /** Makes every such write fail just after it happened, until the handle is closed. */
    public Undo failAfter(String operation, String table) {
        ownerJdbc
                .sql(
                        """
                        CREATE OR REPLACE FUNCTION injected_failure() RETURNS trigger
                        LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'injected failure'; END $$
                        """)
                .update();
        ownerJdbc
                .sql(
                        "CREATE TRIGGER injected_failure AFTER %s ON %s EXECUTE FUNCTION injected_failure()"
                                .formatted(operation, table))
                .update();
        return () -> ownerJdbc.sql("DROP TRIGGER injected_failure ON " + table).update();
    }

    public boolean somebodyWaitsForALock() {
        return ownerJdbc
                .sql("SELECT EXISTS (SELECT 1 FROM pg_locks WHERE NOT granted)")
                .query(Boolean.class)
                .single();
    }

    public interface Undo extends AutoCloseable {

        @Override
        void close();
    }

    public void assertInvariantsHold() {
        for (Invariant invariant : Invariant.values()) {
            assertThat(audit.countViolations(invariant)).as(invariant.name()).isZero();
        }
    }
}
