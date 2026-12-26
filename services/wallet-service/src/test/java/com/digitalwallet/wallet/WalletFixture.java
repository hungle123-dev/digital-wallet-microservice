package com.digitalwallet.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalwallet.wallet.application.port.in.CreateWalletUseCase;
import com.digitalwallet.wallet.application.port.in.TopUpWalletCommand;
import com.digitalwallet.wallet.application.port.in.TopUpWalletUseCase;
import com.digitalwallet.wallet.application.port.out.LedgerAudit;
import com.digitalwallet.wallet.domain.Invariant;
import com.digitalwallet.wallet.domain.Money;
import java.util.Currency;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Puts money into wallets through the real use cases and reads the stored result back. */
@TestComponent
public class WalletFixture {

    public static final Currency VND = Currency.getInstance("VND");

    private final CreateWalletUseCase createWallet;
    private final TopUpWalletUseCase topUpWallet;
    private final LedgerAudit audit;
    private final JdbcClient jdbc;

    WalletFixture(
            CreateWalletUseCase createWallet,
            TopUpWalletUseCase topUpWallet,
            LedgerAudit audit,
            JdbcClient jdbc) {
        this.createWallet = createWallet;
        this.topUpWallet = topUpWallet;
        this.audit = audit;
        this.jdbc = jdbc;
    }

    public static Money vnd(long amount) {
        return new Money(amount, VND);
    }

    /** Creates a user with a wallet and returns the user's id. */
    public UUID userWithBalance(long amount) {
        UUID userId = UUID.randomUUID();
        createWallet.create(userId, VND);
        if (amount > 0) {
            topUpWallet.topUp(new TopUpWalletCommand(UUID.randomUUID(), userId, vnd(amount)));
        }
        return userId;
    }

    public long balanceOf(UUID userId) {
        return jdbc.sql("SELECT available_balance FROM wallets WHERE user_id = :userId")
                .param("userId", userId)
                .query(Long.class)
                .single();
    }

    public void assertInvariantsHold() {
        for (Invariant invariant : Invariant.values()) {
            assertThat(audit.countViolations(invariant)).as(invariant.name()).isZero();
        }
    }
}
