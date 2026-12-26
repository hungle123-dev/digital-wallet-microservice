package com.digitalwallet.wallet.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TransferLimitsTest {

    private final TransferLimits limits = new TransferLimits(1_000, 20_000, 50_000);

    @ParameterizedTest
    @CsvSource({
        "999, 0, false",
        "1000, 0, true",
        "20000, 0, true",
        "20001, 0, false",
        "20000, 30000, true",
        "20000, 30001, false"
    })
    void boundariesAreInclusive(long amount, long sentToday, boolean allowed) {
        assertThat(limits.allow(amount, sentToday)).isEqualTo(allowed);
    }

    @Test
    void detectsContradictingConfiguration() {
        assertThat(limits.isOrdered()).isTrue();
        assertThat(new TransferLimits(20_001, 20_000, 50_000).isOrdered()).isFalse();
        assertThat(new TransferLimits(1_000, 50_001, 50_000).isOrdered()).isFalse();
    }
}
