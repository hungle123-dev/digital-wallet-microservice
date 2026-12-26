package com.digitalwallet.wallet.adapter.in.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalwallet.wallet.WalletFixture;
import com.digitalwallet.wallet.WalletIntegrationTest;
import com.digitalwallet.wallet.domain.Invariant;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Damages stored data behind the service's back, then repairs it for the other tests. */
@WalletIntegrationTest
class InvariantCheckJobIT {

    @Autowired private InvariantCheckJob job;
    @Autowired private WalletFixture wallets;
    @Autowired private MeterRegistry meters;

    @Test
    void reportsZeroForSoundData() {
        wallets.userWithBalance(100_000);

        assertViolations(0, 0, 0);
    }

    @Test
    void detectsBalanceThatDiffersFromTheLedger() {
        UUID userId = wallets.userWithBalance(100_000);

        changeBalance("available_balance", userId, 1);
        assertViolations(0, 1, 0);

        changeBalance("available_balance", userId, -1);
        assertViolations(0, 0, 0);
    }

    @Test
    void detectsHeldBalanceWithoutHold() {
        UUID userId = wallets.userWithBalance(100_000);

        changeBalance("held_balance", userId, 1);
        assertViolations(0, 1, 1);

        changeBalance("held_balance", userId, -1);
    }

    /** The database refuses such a row, so its triggers have to be switched off first. */
    @Test
    void detectsTransactionWithoutEntries() {
        JdbcClient owner = wallets.ownerJdbc();
        owner.sql("ALTER TABLE ledger_transactions DISABLE TRIGGER USER").update();
        try {
            owner.sql(
                            """
                            INSERT INTO ledger_transactions (id, type, reference_id, created_at)
                            VALUES (gen_random_uuid(), 'BROKEN', gen_random_uuid(), now())
                            """)
                    .update();
            assertViolations(1, 0, 0);
        } finally {
            owner.sql("DELETE FROM ledger_transactions WHERE type = 'BROKEN'").update();
            owner.sql("ALTER TABLE ledger_transactions ENABLE TRIGGER USER").update();
        }
    }

    private void changeBalance(String column, UUID userId, long difference) {
        wallets.ownerJdbc()
                .sql(
                        "UPDATE wallets SET %1$s = %1$s + :difference WHERE user_id = :userId"
                                .formatted(column))
                .param("difference", difference)
                .param("userId", userId)
                .update();
    }

    private void assertViolations(double transactions, double balances, double holds) {
        job.run();

        assertThat(violationsOf(Invariant.BALANCED_TRANSACTIONS)).isEqualTo(transactions);
        assertThat(violationsOf(Invariant.WALLET_BALANCES)).isEqualTo(balances);
        assertThat(violationsOf(Invariant.HELD_BALANCES)).isEqualTo(holds);
    }

    private double violationsOf(Invariant invariant) {
        return meters.get("wallet.invariant.violations")
                .tag("invariant", invariant.name())
                .gauge()
                .value();
    }
}
