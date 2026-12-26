package com.digitalwallet.wallet.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Currency;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    private static final Currency VND = Currency.getInstance("VND");
    private static final Money USD_ONE = new Money(1, Currency.getInstance("USD"));

    @Test
    void addsAndSubtracts() {
        assertThat(vnd(300).plus(vnd(200))).isEqualTo(vnd(500));
        assertThat(vnd(300).minus(vnd(300))).isEqualTo(vnd(0));
    }

    @Test
    void comparesAmounts() {
        assertThat(vnd(1).isLessThan(vnd(2))).isTrue();
        assertThat(vnd(2).isLessThan(vnd(2))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, Long.MIN_VALUE, Money.MAX_AMOUNT + 1, Long.MAX_VALUE})
    void rejectsAmountOutOfRange(long amount) {
        assertThatIllegalArgumentException().isThrownBy(() -> vnd(amount));
    }

    @Test
    void acceptsLargestAmountButNeverExceedsIt() {
        Money largest = vnd(Money.MAX_AMOUNT);

        assertThat(largest.amount()).isEqualTo(9_007_199_254_740_991L);
        assertThatIllegalArgumentException().isThrownBy(() -> largest.plus(vnd(1)));
    }

    @Test
    void rejectsNegativeResult() {
        assertThatIllegalArgumentException().isThrownBy(() -> vnd(1).minus(vnd(2)));
    }

    @Test
    void rejectsMissingCurrency() {
        assertThatNullPointerException().isThrownBy(() -> new Money(1, null));
    }

    @Test
    void neverMixesCurrencies() {
        assertThatIllegalArgumentException().isThrownBy(() -> vnd(1).plus(USD_ONE));
        assertThatIllegalArgumentException().isThrownBy(() -> vnd(1).minus(USD_ONE));
        assertThatIllegalArgumentException().isThrownBy(() -> vnd(1).isLessThan(USD_ONE));
    }

    private static Money vnd(long amount) {
        return new Money(amount, VND);
    }
}
