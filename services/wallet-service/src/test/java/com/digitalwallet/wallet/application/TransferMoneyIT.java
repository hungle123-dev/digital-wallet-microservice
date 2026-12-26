package com.digitalwallet.wallet.application;

import static com.digitalwallet.wallet.WalletFixture.vnd;
import static com.digitalwallet.wallet.domain.Rejections.assertRejectedWith;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.digitalwallet.wallet.WalletFixture;
import com.digitalwallet.wallet.WalletIntegrationTest;
import com.digitalwallet.wallet.application.port.in.TransferMoneyCommand;
import com.digitalwallet.wallet.application.port.in.TransferMoneyUseCase;
import com.digitalwallet.wallet.application.port.in.TransferOutcome;
import com.digitalwallet.wallet.domain.ErrorCode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

@WalletIntegrationTest
class TransferMoneyIT {

    private static final String KEY = "a-key-for-this-transfer";

    @Autowired private TransferMoneyUseCase transferMoney;
    @Autowired private WalletFixture wallets;
    @Autowired private JdbcClient jdbc;

    private UUID sender;
    private UUID receiver;

    @BeforeEach
    void createWallets() {
        sender = wallets.userWithBalance(100_000);
        receiver = wallets.userWithBalance(0);
    }

    @AfterEach
    void invariantsHold() {
        wallets.assertInvariantsHold();
    }

    @Test
    void movesMoneyAndRecordsEveryStep() {
        TransferOutcome outcome = transfer(KEY, receiver, 30_000);

        assertThat(outcome.replayed()).isFalse();
        assertThat(wallets.balanceOf(sender)).isEqualTo(70_000);
        assertThat(wallets.balanceOf(receiver)).isEqualTo(30_000);
        assertThat(balancesAfter(outcome.transfer().id())).containsExactly(70_000L, 30_000L);
        assertThat(outboxPayload(outcome.transfer().id()))
                .contains("TransferCompleted", sender.toString(), receiver.toString())
                .doesNotContain("lunch");
    }

    /** T-05, and the simple half of T-04. */
    @Test
    void sameKeyReplaysTheFirstResultAndRejectsOtherContent() {
        TransferOutcome first = transfer(KEY, receiver, 30_000);

        TransferOutcome repeated = transfer(KEY, receiver, 30_000);

        assertThat(repeated).isEqualTo(new TransferOutcome(first.transfer(), true));
        assertRejectedWith(ErrorCode.IDEMPOTENCY_KEY_REUSED, () -> transfer(KEY, receiver, 30_001));
        assertThat(wallets.balanceOf(sender)).isEqualTo(70_000);
    }

    @Test
    void keysOfDifferentUsersDoNotCollide() {
        UUID otherSender = wallets.userWithBalance(100_000);
        transfer(KEY, receiver, 30_000);

        TransferOutcome other =
                transferMoney.transfer(
                        new TransferMoneyCommand(otherSender, receiver, vnd(30_000), null, KEY));

        assertThat(other.replayed()).isFalse();
    }

    @Test
    void rejectsWhatTheRulesForbid() {
        UUID rich = wallets.userWithBalance(90_000_000);
        UUID nobody = UUID.randomUUID();

        assertRejectedWith(ErrorCode.INSUFFICIENT_BALANCE, () -> transfer(KEY, receiver, 100_001));
        assertRejectedWith(ErrorCode.LIMIT_EXCEEDED, () -> transfer(KEY, receiver, 999));
        assertRejectedWith(
                ErrorCode.LIMIT_EXCEEDED,
                () ->
                        transferMoney.transfer(
                                new TransferMoneyCommand(
                                        rich, receiver, vnd(20_000_001), null, KEY)));
        assertRejectedWith(
                ErrorCode.SELF_TRANSFER_NOT_ALLOWED, () -> transfer(KEY, sender, 30_000));
        assertRejectedWith(ErrorCode.RESOURCE_NOT_FOUND, () -> transfer(KEY, nobody, 30_000));

        assertNothingHappened();
    }

    @Test
    void frozenWalletCanNeitherSendNorReceive() {
        UUID frozen = wallets.userWithBalance(100_000);
        wallets.freeze(frozen);

        assertRejectedWith(ErrorCode.WALLET_NOT_ACTIVE, () -> transfer(KEY, frozen, 30_000));
        assertRejectedWith(
                ErrorCode.WALLET_NOT_ACTIVE,
                () ->
                        transferMoney.transfer(
                                new TransferMoneyCommand(
                                        frozen, receiver, vnd(30_000), null, KEY)));
        assertNothingHappened();
    }

    @Test
    void rejectedKeyCanBeUsedAgain() {
        assertRejectedWith(ErrorCode.INSUFFICIENT_BALANCE, () -> transfer(KEY, receiver, 100_001));

        assertThat(transfer(KEY, receiver, 100_000).replayed()).isFalse();
    }

    /** T-07: the database fails right after each write, in the order the use case makes them. */
    @ParameterizedTest
    @CsvSource({
        "INSERT, idempotency_keys",
        "INSERT, transfers",
        "INSERT, ledger_transactions",
        "INSERT, ledger_entries",
        "UPDATE, wallets",
        "INSERT, outbox_events",
        "UPDATE, idempotency_keys"
    })
    void failureAfterAnyWriteLeavesNoTrace(String operation, String table) {
        try (var _ = wallets.failAfter(operation, table)) {
            assertThatThrownBy(() -> transfer(KEY, receiver, 30_000))
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("injected failure");
        }

        assertNothingHappened();
        assertThat(transfer(KEY, receiver, 30_000).replayed()).isFalse();
    }

    private TransferOutcome transfer(String key, UUID to, long amount) {
        return transferMoney.transfer(
                new TransferMoneyCommand(sender, to, vnd(amount), "lunch", key));
    }

    private void assertNothingHappened() {
        assertThat(wallets.balanceOf(sender)).isEqualTo(100_000);
        assertThat(wallets.balanceOf(receiver)).isZero();
        Map<String, String> traces =
                Map.of(
                        "keys", "SELECT count(*) FROM idempotency_keys WHERE user_id = :sender",
                        "transfers",
                                """
                                SELECT count(*) FROM transfers t
                                JOIN wallets w ON w.id = t.from_wallet_id
                                WHERE w.user_id = :sender
                                """,
                        "events",
                                """
                                SELECT count(*) FROM outbox_events
                                WHERE payload -> 'data' ->> 'fromUserId' = CAST(:sender AS text)
                                """);
        traces.forEach((name, sql) ->
                assertThat(jdbc.sql(sql).param("sender", sender).query(Long.class).single())
                        .as(name)
                        .isZero());
    }

    private List<Long> balancesAfter(UUID transferId) {
        return jdbc.sql(
                        """
                        SELECT e.balance_after
                        FROM ledger_entries e
                        JOIN ledger_transactions t ON t.id = e.transaction_id
                        WHERE t.type = 'TRANSFER' AND t.reference_id = :transferId
                        ORDER BY e.id
                        """)
                .param("transferId", transferId)
                .query(Long.class)
                .list();
    }

    private String outboxPayload(UUID transferId) {
        return jdbc.sql("SELECT payload FROM outbox_events WHERE message_key = :key")
                .param("key", transferId.toString())
                .query(String.class)
                .single();
    }
}
