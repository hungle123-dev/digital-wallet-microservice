package com.digitalwallet.wallet.adapter.out.persistence;

import com.digitalwallet.wallet.application.port.in.EntryView;
import com.digitalwallet.wallet.application.port.out.LedgerRepository;
import com.digitalwallet.wallet.domain.AccountType;
import com.digitalwallet.wallet.domain.Direction;
import com.digitalwallet.wallet.domain.LedgerEntry;
import com.digitalwallet.wallet.domain.LedgerTransaction;
import com.digitalwallet.wallet.domain.Money;
import com.digitalwallet.wallet.domain.TransactionType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcLedgerRepository implements LedgerRepository {

    private final JdbcClient jdbc;
    private final Clock clock;

    JdbcLedgerRepository(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public void append(LedgerTransaction transaction, List<PostedEntry> entries) {
        jdbc.sql(
                        """
                        INSERT INTO ledger_transactions (id, type, reference_id, created_at)
                        VALUES (:id, :type, :referenceId, :now)
                        """)
                .param("id", transaction.id())
                .param("type", transaction.type().name())
                .param("referenceId", transaction.referenceId())
                .param("now", OffsetDateTime.now(clock))
                .update();
        entries.forEach(posted -> insertEntry(transaction.id(), posted));
    }

    private void insertEntry(UUID transactionId, PostedEntry posted) {
        LedgerEntry entry = posted.entry();
        jdbc.sql(
                        """
                        INSERT INTO ledger_entries
                            (transaction_id, account_id, direction, amount, balance_after)
                        VALUES (:transactionId, :accountId, :direction, :amount, :balanceAfter)
                        """)
                .param("transactionId", transactionId)
                .param("accountId", accountIdOf(entry))
                .param("direction", entry.direction().name())
                .param("amount", entry.money().amount())
                .param("balanceAfter", amountOrNull(posted.balanceAfter()))
                .update();
    }

    private UUID accountIdOf(LedgerEntry entry) {
        // IS NOT DISTINCT FROM would cover both cases but cannot use the index.
        String owner = entry.walletId() == null ? "wallet_id IS NULL" : "wallet_id = :walletId";
        return jdbc.sql(
                        "SELECT id FROM ledger_accounts WHERE type = :type AND currency = :currency AND "
                                + owner)
                .param("type", entry.account().name())
                .param("currency", entry.money().currency().getCurrencyCode())
                .param("walletId", entry.walletId())
                .query(UUID.class)
                .single();
    }

    private static @Nullable Long amountOrNull(@Nullable Money money) {
        return money == null ? null : money.amount();
    }

    @Override
    public Optional<LedgerTransaction> find(TransactionType type, UUID referenceId) {
        return jdbc.sql(
                        """
                        SELECT id FROM ledger_transactions
                        WHERE type = :type AND reference_id = :referenceId
                        """)
                .param("type", type.name())
                .param("referenceId", referenceId)
                .query(UUID.class)
                .optional()
                .map(id -> new LedgerTransaction(id, type, referenceId, entriesOf(id)));
    }

    private List<LedgerEntry> entriesOf(UUID transactionId) {
        return jdbc.sql(
                        """
                        SELECT a.type, a.wallet_id, a.currency, e.direction, e.amount
                        FROM ledger_entries e
                        JOIN ledger_accounts a ON a.id = e.account_id
                        WHERE e.transaction_id = :transactionId
                        ORDER BY e.id
                        """)
                .param("transactionId", transactionId)
                .query((row, rowNumber) -> toEntry(row))
                .list();
    }

    private static LedgerEntry toEntry(ResultSet row) throws SQLException {
        return new LedgerEntry(
                AccountType.valueOf(row.getString("type")),
                row.getObject("wallet_id", UUID.class),
                Direction.valueOf(row.getString("direction")),
                new Money(row.getLong("amount"), Currency.getInstance(row.getString("currency"))));
    }

    @Override
    public List<EntryView> findEntries(UUID walletId, long beforeEntryId, int count) {
        return jdbc.sql(
                        """
                        SELECT e.id, t.type,
                               CASE e.direction WHEN 'CREDIT' THEN 'IN' ELSE 'OUT' END AS direction,
                               e.amount, a.currency, e.balance_after, t.reference_id, t.created_at
                        FROM ledger_accounts a
                        JOIN ledger_entries e ON e.account_id = a.id
                        JOIN ledger_transactions t ON t.id = e.transaction_id
                        WHERE a.wallet_id = :walletId
                          AND a.type = 'USER_AVAILABLE'
                          AND e.id < :beforeEntryId
                        ORDER BY e.id DESC
                        LIMIT :count
                        """)
                .param("walletId", walletId)
                .param("beforeEntryId", beforeEntryId)
                .param("count", count)
                .query(EntryView.class)
                .list();
    }
}
