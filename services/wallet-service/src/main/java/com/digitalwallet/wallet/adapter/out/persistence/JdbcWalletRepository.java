package com.digitalwallet.wallet.adapter.out.persistence;

import com.digitalwallet.wallet.application.port.in.WalletView;
import com.digitalwallet.wallet.application.port.out.WalletRepository;
import com.digitalwallet.wallet.domain.AccountType;
import com.digitalwallet.wallet.domain.Money;
import com.digitalwallet.wallet.domain.Wallet;
import com.digitalwallet.wallet.domain.WalletStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcWalletRepository implements WalletRepository {

    private final JdbcClient jdbc;
    private final Clock clock;

    JdbcWalletRepository(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public void createIfAbsent(UUID userId, Currency currency) {
        UUID walletId = UUID.randomUUID();
        int created =
                jdbc.sql(
                                """
                                INSERT INTO wallets
                                    (id, user_id, currency, status, created_at, updated_at)
                                VALUES (:id, :userId, :currency, :status, :now, :now)
                                ON CONFLICT (user_id, currency) DO NOTHING
                                """)
                        .param("id", walletId)
                        .param("userId", userId)
                        .param("currency", currency.getCurrencyCode())
                        .param("status", WalletStatus.ACTIVE.name())
                        .param("now", OffsetDateTime.now(clock))
                        .update();
        if (created == 1) {
            createAccount(walletId, AccountType.USER_AVAILABLE, currency);
            createAccount(walletId, AccountType.USER_HELD, currency);
        }
    }

    private void createAccount(UUID walletId, AccountType type, Currency currency) {
        jdbc.sql(
                        """
                        INSERT INTO ledger_accounts (id, wallet_id, type, currency)
                        VALUES (:id, :walletId, :type, :currency)
                        """)
                .param("id", UUID.randomUUID())
                .param("walletId", walletId)
                .param("type", type.name())
                .param("currency", currency.getCurrencyCode())
                .update();
    }

    @Override
    public Optional<WalletView> findByUser(UUID userId, Currency currency) {
        return jdbc.sql(
                        """
                        SELECT id, status, currency, available_balance, held_balance
                        FROM wallets
                        WHERE user_id = :userId AND currency = :currency
                        """)
                .param("userId", userId)
                .param("currency", currency.getCurrencyCode())
                .query(WalletView.class)
                .optional();
    }

    @Override
    public Optional<UUID> findIdByUser(UUID userId, Currency currency) {
        return jdbc.sql("SELECT id FROM wallets WHERE user_id = :userId AND currency = :currency")
                .param("userId", userId)
                .param("currency", currency.getCurrencyCode())
                .query(UUID.class)
                .optional();
    }

    @Override
    public Map<UUID, Wallet> lockAll(Collection<UUID> walletIds) {
        return jdbc
                .sql(
                        """
                        SELECT id, status, currency, available_balance, held_balance
                        FROM wallets
                        WHERE id IN (:ids)
                        ORDER BY id
                        FOR UPDATE
                        """)
                .param("ids", walletIds)
                .query((row, rowNumber) -> toWallet(row))
                .list()
                .stream()
                .collect(Collectors.toMap(Wallet::id, Function.identity()));
    }

    @Override
    public void saveBalances(Wallet wallet) {
        jdbc.sql(
                        """
                        UPDATE wallets
                        SET available_balance = :available, held_balance = :held, updated_at = :now
                        WHERE id = :id
                        """)
                .param("available", wallet.available().amount())
                .param("held", wallet.held().amount())
                .param("now", OffsetDateTime.now(clock))
                .param("id", wallet.id())
                .update();
    }

    private static Wallet toWallet(ResultSet row) throws SQLException {
        Currency currency = Currency.getInstance(row.getString("currency"));
        return new Wallet(
                row.getObject("id", UUID.class),
                WalletStatus.valueOf(row.getString("status")),
                new Money(row.getLong("available_balance"), currency),
                new Money(row.getLong("held_balance"), currency));
    }
}
