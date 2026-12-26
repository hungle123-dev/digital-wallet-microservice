package com.digitalwallet.wallet.adapter.out.persistence;

import com.digitalwallet.wallet.application.port.out.LedgerAudit;
import com.digitalwallet.wallet.domain.Invariant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Recomputes the invariants from the raw rows, without trusting any stored balance. */
@Repository
class JdbcLedgerAudit implements LedgerAudit {

    private static final String UNBALANCED_TRANSACTIONS =
            """
            SELECT t.id
            FROM ledger_transactions t
            LEFT JOIN ledger_entries e ON e.transaction_id = t.id
            LEFT JOIN ledger_accounts a ON a.id = e.account_id
            GROUP BY t.id
            HAVING count(e.id) < 2
                OR count(DISTINCT a.currency) <> 1
                OR sum(CASE e.direction WHEN 'DEBIT' THEN e.amount ELSE -e.amount END) <> 0
            """;

    private static final String WRONG_WALLET_BALANCES =
            """
            SELECT w.id
            FROM wallets w
            LEFT JOIN ledger_accounts a ON a.wallet_id = w.id
            LEFT JOIN ledger_entries e ON e.account_id = a.id
            GROUP BY w.id
            HAVING w.available_balance <> coalesce(sum(
                       CASE e.direction WHEN 'CREDIT' THEN e.amount ELSE -e.amount END
                   ) FILTER (WHERE a.type = 'USER_AVAILABLE'), 0)
                OR w.held_balance <> coalesce(sum(
                       CASE e.direction WHEN 'CREDIT' THEN e.amount ELSE -e.amount END
                   ) FILTER (WHERE a.type = 'USER_HELD'), 0)
            """;

    private static final String WRONG_HELD_BALANCES =
            """
            SELECT w.id
            FROM wallets w
            LEFT JOIN holds h ON h.wallet_id = w.id AND h.status = 'ACTIVE'
            GROUP BY w.id
            HAVING w.held_balance <> coalesce(sum(h.amount), 0)
            """;

    private final JdbcClient jdbc;

    JdbcLedgerAudit(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long countViolations(Invariant invariant) {
        String violations =
                switch (invariant) {
                    case BALANCED_TRANSACTIONS -> UNBALANCED_TRANSACTIONS;
                    case WALLET_BALANCES -> WRONG_WALLET_BALANCES;
                    case HELD_BALANCES -> WRONG_HELD_BALANCES;
                };
        // A full scan outlives the limit meant for requests.
        jdbc.sql("SET LOCAL statement_timeout = '5min'").update();
        return jdbc.sql("SELECT count(*) FROM (" + violations + ") AS violations")
                .query(Long.class)
                .single();
    }
}
