package com.digitalwallet.wallet.domain;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One side of a ledger transaction. {@code walletId} is null for system accounts only. */
public record LedgerEntry(
        AccountType account, @Nullable UUID walletId, Direction direction, Money money) {

    public LedgerEntry {
        Objects.requireNonNull(direction);
        if ((account == AccountType.GATEWAY_CLEARING) != (walletId == null)) {
            throw new IllegalArgumentException("only user accounts belong to a wallet");
        }
        if (money.amount() == 0) {
            throw new IllegalArgumentException("an entry must move money");
        }
    }
}
