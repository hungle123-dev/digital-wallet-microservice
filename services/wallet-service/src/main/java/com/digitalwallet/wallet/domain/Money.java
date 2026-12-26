package com.digitalwallet.wallet.domain;

import java.util.Currency;
import java.util.Objects;

/** An amount in the smallest unit of its currency: 50,000 VND is {@code 50000}. */
public record Money(long amount, Currency currency) {

    /** JavaScript clients cannot read larger integers exactly. */
    public static final long MAX_AMOUNT = (1L << 53) - 1;

    public Money {
        Objects.requireNonNull(currency);
        if (amount < 0 || amount > MAX_AMOUNT) {
            throw new IllegalArgumentException("amount out of range: " + amount);
        }
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(amount, other.amount), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(amount, other.amount), currency);
    }

    public boolean isLessThan(Money other) {
        requireSameCurrency(other);
        return amount < other.amount;
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException(
                    "currency mismatch: " + currency + " and " + other.currency);
        }
    }
}
