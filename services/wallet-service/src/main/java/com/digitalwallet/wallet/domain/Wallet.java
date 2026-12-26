package com.digitalwallet.wallet.domain;

import java.util.Objects;
import java.util.UUID;

/** Balances of one wallet. They change only by applying ledger entries. */
public final class Wallet {

    private final UUID id;
    private final WalletStatus status;
    private Money available;
    private Money held;

    public Wallet(UUID id, WalletStatus status, Money available, Money held) {
        this.id = Objects.requireNonNull(id);
        this.status = Objects.requireNonNull(status);
        this.available = Objects.requireNonNull(available);
        this.held = Objects.requireNonNull(held);
    }

    public void requireActive() {
        if (status != WalletStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.WALLET_NOT_ACTIVE);
        }
    }

    /** Returns the new balance of the account the entry belongs to. */
    public Money apply(LedgerEntry entry) {
        if (!id.equals(entry.walletId())) {
            throw new IllegalArgumentException("entry does not belong to wallet " + id);
        }
        return switch (entry.account()) {
            case USER_AVAILABLE -> available = balanceAfter(available, entry);
            case USER_HELD -> held = balanceAfter(held, entry);
            case GATEWAY_CLEARING -> throw new IllegalStateException("not a wallet account");
        };
    }

    /** The system owes this money to the user, so a credit increases it and a debit reduces it. */
    private static Money balanceAfter(Money balance, LedgerEntry entry) {
        return switch (entry.direction()) {
            case CREDIT -> balance.plus(entry.money());
            case DEBIT -> {
                if (balance.isLessThan(entry.money())) {
                    throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE);
                }
                yield balance.minus(entry.money());
            }
        };
    }

    public UUID id() {
        return id;
    }

    public Money available() {
        return available;
    }

    public Money held() {
        return held;
    }
}
