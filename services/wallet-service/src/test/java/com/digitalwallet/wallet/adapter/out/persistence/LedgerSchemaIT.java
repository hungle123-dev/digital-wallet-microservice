package com.digitalwallet.wallet.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.digitalwallet.wallet.WalletIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/** T-08: the database protects the ledger on its own, without any help from Java code. */
@WalletIntegrationTest
class LedgerSchemaIT {

    @Autowired private JdbcClient jdbc;
    @Autowired private TransactionTemplate transaction;

    private JdbcClient ownerJdbc;
    private UUID clearing;
    private UUID available;

    @BeforeEach
    void createWallet(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.flyway.user}") String owner,
            @Value("${spring.flyway.password}") String password) {
        ownerJdbc = JdbcClient.create(new DriverManagerDataSource(url, owner, password));
        clearing =
                jdbc.sql(
                                """
                                SELECT id FROM ledger_accounts
                                WHERE type = 'GATEWAY_CLEARING' AND currency = 'VND'
                                """)
                        .query(UUID.class)
                        .single();
        available = insertAccount(insertWallet("VND"), "VND");
    }

    @Test
    void acceptsBalancedTransaction() {
        assertThatCode(this::insertBalancedTransaction).doesNotThrowAnyException();
    }

    @Test
    void rejectsUnequalDebitAndCredit() {
        assertRejectedAtCommit(() -> {
            UUID id = insertTransaction();
            insertEntry(id, clearing, "DEBIT", 100);
            insertEntry(id, available, "CREDIT", 99);
        });
    }

    @Test
    void rejectsTransactionWithoutEntries() {
        assertRejectedAtCommit(this::insertTransaction);
    }

    @Test
    void rejectsMixedCurrencies() {
        UUID usdAccount = insertAccount(insertWallet("USD"), "USD");

        assertRejectedAtCommit(() -> {
            UUID id = insertTransaction();
            insertEntry(id, clearing, "DEBIT", 100);
            insertEntry(id, usdAccount, "CREDIT", 100);
        });
    }

    @Test
    void rejectsAccountInAnotherCurrencyThanItsWallet() {
        UUID vndWallet = insertWallet("VND");

        assertThatThrownBy(() -> insertAccount(vndWallet, "USD"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsEntryAddedLaterThatBreaksTheBalance() {
        UUID id = insertBalancedTransaction();

        assertRejectedAtCommit(() -> insertEntry(id, available, "CREDIT", 1));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "UPDATE ledger_entries SET amount = 1",
                "DELETE FROM ledger_entries",
                "TRUNCATE ledger_entries",
                "UPDATE ledger_transactions SET type = 'X'",
                "DELETE FROM ledger_transactions"
            })
    void nobodyCanRewriteTheLedger(String sql) {
        insertBalancedTransaction();

        assertThatThrownBy(() -> jdbc.sql(sql).update())
                .hasMessageContaining("permission denied for table");
        assertThatThrownBy(() -> ownerJdbc.sql(sql).update())
                .hasMessageContaining("the ledger is append-only");
    }

    @Test
    void rejectsNegativeBalance() {
        assertThatThrownBy(() -> jdbc.sql("UPDATE wallets SET available_balance = -1").update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "UPDATE wallets SET user_id = gen_random_uuid()",
                "UPDATE wallets SET status = 'FROZEN'",
                "UPDATE transfers SET amount = 1",
                "DELETE FROM wallets",
                "DELETE FROM transfers"
            })
    void runtimeAccountCannotChangeFixedData(String sql) {
        assertThatThrownBy(() -> jdbc.sql(sql).update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("permission denied for table");
    }

    private void assertRejectedAtCommit(Runnable statements) {
        assertThatThrownBy(() ->
                        transaction.executeWithoutResult(status ->
                                assertThatCode(statements::run).doesNotThrowAnyException()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("is not balanced");
    }

    private UUID insertBalancedTransaction() {
        UUID id =
                transaction.execute(status -> {
                    UUID transactionId = insertTransaction();
                    insertEntry(transactionId, clearing, "DEBIT", 100);
                    insertEntry(transactionId, available, "CREDIT", 100);
                    creditStoredBalance(100);
                    return transactionId;
                });
        assertThat(id).isNotNull();
        return id;
    }

    /** The database is shared, so committed entries must not leave the balance behind (INV-2). */
    private void creditStoredBalance(long amount) {
        jdbc.sql(
                        """
                        UPDATE wallets SET available_balance = available_balance + :amount
                        WHERE id = (SELECT wallet_id FROM ledger_accounts WHERE id = :accountId)
                        """)
                .param("amount", amount)
                .param("accountId", available)
                .update();
    }

    private UUID insertWallet(String currency) {
        UUID id = UUID.randomUUID();
        jdbc.sql(
                        """
                        INSERT INTO wallets (id, user_id, currency, status, created_at, updated_at)
                        VALUES (:id, gen_random_uuid(), :currency, 'ACTIVE', now(), now())
                        """)
                .param("id", id)
                .param("currency", currency)
                .update();
        return id;
    }

    private UUID insertAccount(UUID walletId, String currency) {
        UUID id = UUID.randomUUID();
        jdbc.sql(
                        """
                        INSERT INTO ledger_accounts (id, wallet_id, type, currency)
                        VALUES (:id, :walletId, 'USER_AVAILABLE', :currency)
                        """)
                .param("id", id)
                .param("walletId", walletId)
                .param("currency", currency)
                .update();
        return id;
    }

    private UUID insertTransaction() {
        UUID id = UUID.randomUUID();
        jdbc.sql(
                        """
                        INSERT INTO ledger_transactions (id, type, reference_id, created_at)
                        VALUES (:id, 'TOPUP', gen_random_uuid(), now())
                        """)
                .param("id", id)
                .update();
        return id;
    }

    private void insertEntry(UUID transactionId, UUID accountId, String direction, long amount) {
        jdbc.sql(
                        """
                        INSERT INTO ledger_entries (transaction_id, account_id, direction, amount)
                        VALUES (:transactionId, :accountId, :direction, :amount)
                        """)
                .param("transactionId", transactionId)
                .param("accountId", accountId)
                .param("direction", direction)
                .param("amount", amount)
                .update();
    }
}
