package com.digitalwallet.wallet.application;

import static com.digitalwallet.wallet.WalletFixture.vnd;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.digitalwallet.wallet.Concurrently;
import com.digitalwallet.wallet.WalletFixture;
import com.digitalwallet.wallet.WalletIntegrationTest;
import com.digitalwallet.wallet.application.port.in.TransferMoneyCommand;
import com.digitalwallet.wallet.application.port.in.TransferMoneyUseCase;
import com.digitalwallet.wallet.application.port.in.TransferOutcome;
import com.digitalwallet.wallet.domain.BusinessException;
import com.digitalwallet.wallet.domain.ErrorCode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Any error other than a business rejection fails these tests, deadlocks included. */
@WalletIntegrationTest
class TransferConcurrencyIT {

    private static final int WORKERS = 50;

    @Autowired private TransferMoneyUseCase transferMoney;
    @Autowired private WalletFixture wallets;
    @Autowired private TransactionTemplate transaction;

    @AfterEach
    void invariantsHold() {
        wallets.assertInvariantsHold();
    }

    @Test
    void t01_randomTransfersKeepTheTotal() throws Exception {
        List<UUID> users = usersWithBalance(10, 100_000);
        Callable<Void> twentyTransfers =
                () -> {
                    for (int i = 0; i < 20; i++) {
                        List<UUID> pair = randomPair(users);
                        tryTransfer(pair.getFirst(), pair.getLast(), 5_000);
                    }
                    return null;
                };

        Concurrently.run(Collections.nCopies(WORKERS, twentyTransfers));

        assertThat(users.stream().mapToLong(wallets::balanceOf).sum()).isEqualTo(1_000_000);
    }

    @Test
    void t02_oppositeTransfersNeverDeadlock() throws Exception {
        UUID a = wallets.userWithBalance(1_000_000);
        UUID b = wallets.userWithBalance(1_000_000);
        List<Callable<Optional<ErrorCode>>> tasks = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            tasks.add(() -> tryTransfer(a, b, 1_000));
            tasks.add(() -> tryTransfer(b, a, 1_000));
        }

        assertThat(Concurrently.run(tasks)).containsOnly(Optional.empty());

        assertThat(wallets.balanceOf(a)).isEqualTo(1_000_000);
        assertThat(wallets.balanceOf(b)).isEqualTo(1_000_000);
    }

    @Test
    void t03_balanceIsNeverSpentTwice() throws Exception {
        UUID sender = wallets.userWithBalance(100_000);
        UUID receiver = wallets.userWithBalance(0);

        List<Optional<ErrorCode>> results =
                Concurrently.run(
                        Collections.nCopies(20, () -> tryTransfer(sender, receiver, 10_000)));

        assertThat(results).filteredOn(Optional::isEmpty).hasSize(10);
        assertThat(results)
                .filteredOn(Optional::isPresent)
                .hasSize(10)
                .containsOnly(Optional.of(ErrorCode.INSUFFICIENT_BALANCE));
        assertThat(wallets.balanceOf(sender)).isZero();
        assertThat(wallets.balanceOf(receiver)).isEqualTo(100_000);
    }

    @Test
    void t04_sameKeyMovesMoneyOnce() throws Exception {
        UUID sender = wallets.userWithBalance(100_000);
        UUID receiver = wallets.userWithBalance(0);
        TransferMoneyCommand command = command(sender, receiver, 10_000);

        List<TransferOutcome> outcomes =
                Concurrently.run(
                        Collections.nCopies(WORKERS, () -> transferMoney.transfer(command)));

        assertThat(outcomes).filteredOn(outcome -> !outcome.replayed()).hasSize(1);
        assertThat(outcomes)
                .extracting(TransferOutcome::transfer)
                .containsOnly(outcomes.getFirst().transfer());
        assertThat(wallets.balanceOf(sender)).isEqualTo(90_000);
    }

    @Test
    void t06_dailyLimitHoldsUnderConcurrency() throws Exception {
        UUID sender = wallets.userWithBalance(200_000_000);
        UUID receiver = wallets.userWithBalance(0);

        List<Optional<ErrorCode>> results =
                Concurrently.run(
                        Collections.nCopies(20, () -> tryTransfer(sender, receiver, 10_000_000)));

        assertThat(results).filteredOn(Optional::isEmpty).hasSize(5);
        assertThat(results)
                .filteredOn(Optional::isPresent)
                .containsOnly(Optional.of(ErrorCode.LIMIT_EXCEEDED));
        assertThat(wallets.balanceOf(receiver)).isEqualTo(50_000_000);
    }

    @Test
    void t17_waitingTransferUsesTheBalanceCommittedMeanwhile() throws Exception {
        UUID sender = wallets.userWithBalance(100_000);
        UUID receiver = wallets.userWithBalance(0);

        CompletableFuture<Optional<ErrorCode>> waiting =
                transaction.execute(status -> {
                    transferMoney.transfer(command(sender, receiver, 80_000));
                    var second =
                            CompletableFuture.supplyAsync(
                                    () -> tryTransfer(sender, receiver, 50_000));
                    await().atMost(2, TimeUnit.SECONDS).until(wallets::somebodyWaitsForALock);
                    return second;
                });

        assertThat(waiting.get(10, TimeUnit.SECONDS)).contains(ErrorCode.INSUFFICIENT_BALANCE);
        assertThat(wallets.balanceOf(sender)).isEqualTo(20_000);
    }

    /** Empty when the money moved, otherwise the reason it did not. */
    private Optional<ErrorCode> tryTransfer(UUID from, UUID to, long amount) {
        try {
            transferMoney.transfer(command(from, to, amount));
            return Optional.empty();
        } catch (BusinessException rejection) {
            return Optional.of(rejection.code());
        }
    }

    private static TransferMoneyCommand command(UUID from, UUID to, long amount) {
        return new TransferMoneyCommand(from, to, vnd(amount), null, UUID.randomUUID().toString());
    }

    private List<UUID> usersWithBalance(int count, long amount) {
        return IntStream.range(0, count).mapToObj(i -> wallets.userWithBalance(amount)).toList();
    }

    private static List<UUID> randomPair(List<UUID> users) {
        List<UUID> shuffled = new ArrayList<>(users);
        Collections.shuffle(shuffled, ThreadLocalRandom.current());
        return shuffled.subList(0, 2);
    }
}
