package com.digitalwallet.wallet.application;

import static com.digitalwallet.wallet.WalletFixture.vnd;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.digitalwallet.wallet.Concurrently;
import com.digitalwallet.wallet.WalletFixture;
import com.digitalwallet.wallet.WalletIntegrationTest;
import com.digitalwallet.wallet.application.port.in.TopUpWalletCommand;
import com.digitalwallet.wallet.application.port.in.TopUpWalletUseCase;
import com.digitalwallet.wallet.domain.BusinessException;
import com.digitalwallet.wallet.domain.ErrorCode;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@WalletIntegrationTest
class TopUpWalletIT {

    @Autowired private TopUpWalletUseCase topUpWallet;
    @Autowired private WalletFixture wallets;

    private final UUID paymentId = UUID.randomUUID();
    private UUID userId;

    @BeforeEach
    void createWallet() {
        userId = wallets.userWithBalance(0);
    }

    @AfterEach
    void invariantsHold() {
        wallets.assertInvariantsHold();
    }

    @Test
    void creditsTheWallet() {
        topUp(userId, 100_000);

        assertThat(wallets.balanceOf(userId)).isEqualTo(100_000);
    }

    @Test
    void creditsOnceWhenCalledManyTimesAtOnce() throws Exception {
        Runnable topUp = () -> topUp(userId, 100_000);

        Concurrently.run(Collections.nCopies(20, Executors.callable(topUp)));

        assertThat(wallets.balanceOf(userId)).isEqualTo(100_000);
    }

    @Test
    void rejectsSamePaymentWithOtherContent() {
        UUID otherUser = wallets.userWithBalance(0);
        topUp(userId, 100_000);

        assertRejectedWith(ErrorCode.IDEMPOTENCY_KEY_REUSED, () -> topUp(userId, 100_001));
        assertRejectedWith(ErrorCode.IDEMPOTENCY_KEY_REUSED, () -> topUp(otherUser, 100_000));

        assertThat(wallets.balanceOf(userId)).isEqualTo(100_000);
        assertThat(wallets.balanceOf(otherUser)).isZero();
    }

    @Test
    void rejectsUserWithoutWallet() {
        assertRejectedWith(ErrorCode.RESOURCE_NOT_FOUND, () -> topUp(UUID.randomUUID(), 100_000));
    }

    private void topUp(UUID receiver, long amount) {
        topUpWallet.topUp(new TopUpWalletCommand(paymentId, receiver, vnd(amount)));
    }

    private static void assertRejectedWith(ErrorCode code, Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.code()).isEqualTo(code));
    }
}
