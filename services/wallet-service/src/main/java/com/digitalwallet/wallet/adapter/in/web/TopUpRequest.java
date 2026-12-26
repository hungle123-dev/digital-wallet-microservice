package com.digitalwallet.wallet.adapter.in.web;

import com.digitalwallet.wallet.application.port.in.TopUpWalletCommand;
import com.digitalwallet.wallet.domain.Money;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.Currency;
import java.util.UUID;

record TopUpRequest(
        @NotNull UUID paymentId,
        @NotNull UUID userId,
        @Positive @Max(Money.MAX_AMOUNT) long amount,
        @NotNull @Pattern(regexp = "VND") String currency) {

    TopUpWalletCommand toCommand() {
        return new TopUpWalletCommand(
                paymentId, userId, new Money(amount, Currency.getInstance(currency)));
    }
}
