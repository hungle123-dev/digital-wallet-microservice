package com.digitalwallet.wallet.adapter.in.web;

import com.digitalwallet.wallet.application.port.in.TransferMoneyCommand;
import com.digitalwallet.wallet.domain.Money;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Currency;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

record TransferRequest(
        @NotNull UUID toUserId,
        @Positive @Max(Money.MAX_AMOUNT) long amount,
        @NotNull @Pattern(regexp = "VND") String currency,
        @Size(max = 140) @Pattern(regexp = "\\P{Cntrl}*") @Nullable String note) {

    TransferMoneyCommand toCommand(UUID fromUserId, String idempotencyKey) {
        return new TransferMoneyCommand(
                fromUserId,
                toUserId,
                new Money(amount, Currency.getInstance(currency)),
                note,
                idempotencyKey);
    }
}
