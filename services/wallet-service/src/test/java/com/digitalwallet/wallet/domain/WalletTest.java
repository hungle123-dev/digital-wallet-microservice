package com.digitalwallet.wallet.domain;

import static com.digitalwallet.wallet.domain.AccountType.GATEWAY_CLEARING;
import static com.digitalwallet.wallet.domain.AccountType.USER_AVAILABLE;
import static com.digitalwallet.wallet.domain.AccountType.USER_HELD;
import static com.digitalwallet.wallet.domain.Direction.CREDIT;
import static com.digitalwallet.wallet.domain.Direction.DEBIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Currency;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class WalletTest {

    private static final UUID ID = UUID.randomUUID();

    private final Wallet wallet = walletWith(WalletStatus.ACTIVE);

    @Test
    void creditIncreasesAndDebitReducesTheAvailableBalance() {
        assertThat(wallet.apply(entry(USER_AVAILABLE, CREDIT, 50))).isEqualTo(vnd(150));
        assertThat(wallet.apply(entry(USER_AVAILABLE, DEBIT, 150))).isEqualTo(vnd(0));

        assertThat(wallet.available()).isEqualTo(vnd(0));
        assertThat(wallet.held()).isEqualTo(vnd(30));
    }

    @Test
    void heldBalanceIsSeparate() {
        assertThat(wallet.apply(entry(USER_HELD, DEBIT, 10))).isEqualTo(vnd(20));

        assertThat(wallet.held()).isEqualTo(vnd(20));
        assertThat(wallet.available()).isEqualTo(vnd(100));
    }

    @Test
    void rejectsDebitAboveTheBalanceAndKeepsIt() {
        assertRejectedWith(
                ErrorCode.INSUFFICIENT_BALANCE,
                () -> wallet.apply(entry(USER_AVAILABLE, DEBIT, 101)));

        assertThat(wallet.available()).isEqualTo(vnd(100));
    }

    @Test
    void rejectsEntryOfAnotherWalletOrOfTheSystem() {
        LedgerEntry foreign = new LedgerEntry(USER_AVAILABLE, UUID.randomUUID(), CREDIT, vnd(1));
        LedgerEntry system = new LedgerEntry(GATEWAY_CLEARING, null, CREDIT, vnd(1));

        assertThatIllegalArgumentException().isThrownBy(() -> wallet.apply(foreign));
        assertThatIllegalArgumentException().isThrownBy(() -> wallet.apply(system));
    }

    @Test
    void onlyActiveWalletPassesTheStatusCheck() {
        assertThatCode(wallet::requireActive).doesNotThrowAnyException();
        assertRejectedWith(
                ErrorCode.WALLET_NOT_ACTIVE, walletWith(WalletStatus.FROZEN)::requireActive);
    }

    private static void assertRejectedWith(ErrorCode code, ThrowingCallable action) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.code()).isEqualTo(code));
    }

    private static Wallet walletWith(WalletStatus status) {
        return new Wallet(ID, status, vnd(100), vnd(30));
    }

    private static LedgerEntry entry(AccountType account, Direction direction, long amount) {
        return new LedgerEntry(account, ID, direction, vnd(amount));
    }

    private static Money vnd(long amount) {
        return new Money(amount, Currency.getInstance("VND"));
    }
}
