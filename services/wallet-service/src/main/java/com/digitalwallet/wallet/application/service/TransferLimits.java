package com.digitalwallet.wallet.application.service;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** BR-01 and BR-02, in VND. */
@Validated
@ConfigurationProperties("wallet.transfer-limits")
record TransferLimits(
        @Positive long minPerTransfer, @Positive long maxPerTransfer, @Positive long maxPerDay) {

    boolean allow(long amount, long sentToday) {
        return amount >= minPerTransfer
                && amount <= maxPerTransfer
                && Math.addExact(sentToday, amount) <= maxPerDay;
    }

    @AssertTrue(message = "limits must satisfy min-per-transfer <= max-per-transfer <= max-per-day")
    boolean isOrdered() {
        return minPerTransfer <= maxPerTransfer && maxPerTransfer <= maxPerDay;
    }
}
