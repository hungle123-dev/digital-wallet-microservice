package com.digitalwallet.wallet.application.port.in;

import com.digitalwallet.wallet.domain.TransactionType;
import java.time.Instant;
import java.util.UUID;

/** A change of the available balance, seen from the owner's side. */
public record EntryView(
        long id,
        TransactionType type,
        Direction direction,
        long amount,
        String currency,
        long balanceAfter,
        UUID referenceId,
        Instant createdAt) {

    public enum Direction {
        IN,
        OUT
    }
}
