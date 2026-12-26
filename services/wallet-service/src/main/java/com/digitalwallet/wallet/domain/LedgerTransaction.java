package com.digitalwallet.wallet.domain;

import static com.digitalwallet.wallet.domain.AccountType.GATEWAY_CLEARING;
import static com.digitalwallet.wallet.domain.AccountType.USER_AVAILABLE;
import static com.digitalwallet.wallet.domain.Direction.CREDIT;
import static com.digitalwallet.wallet.domain.Direction.DEBIT;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** A balanced set of entries (INV-1). {@code referenceId} is the business object behind it. */
public record LedgerTransaction(
        UUID id, TransactionType type, UUID referenceId, List<LedgerEntry> entries) {

    public LedgerTransaction {
        Objects.requireNonNull(id);
        Objects.requireNonNull(type);
        Objects.requireNonNull(referenceId);
        entries = List.copyOf(entries);
        if (entries.stream().map(entry -> entry.money().currency()).distinct().count() != 1) {
            throw new IllegalArgumentException("entries must share exactly one currency");
        }
        if (total(entries, DEBIT) != total(entries, CREDIT)) {
            throw new IllegalArgumentException("debits and credits differ");
        }
    }

    public static LedgerTransaction topup(UUID paymentId, UUID walletId, Money money) {
        return new LedgerTransaction(
                UUID.randomUUID(),
                TransactionType.TOPUP,
                paymentId,
                List.of(
                        new LedgerEntry(GATEWAY_CLEARING, null, DEBIT, money),
                        new LedgerEntry(USER_AVAILABLE, walletId, CREDIT, money)));
    }

    public static LedgerTransaction transfer(
            UUID transferId, UUID fromWalletId, UUID toWalletId, Money money) {
        return new LedgerTransaction(
                UUID.randomUUID(),
                TransactionType.TRANSFER,
                transferId,
                List.of(
                        new LedgerEntry(USER_AVAILABLE, fromWalletId, DEBIT, money),
                        new LedgerEntry(USER_AVAILABLE, toWalletId, CREDIT, money)));
    }

    private static long total(List<LedgerEntry> entries, Direction direction) {
        return entries.stream()
                .filter(entry -> entry.direction() == direction)
                .mapToLong(entry -> entry.money().amount())
                .reduce(0, Math::addExact);
    }
}
