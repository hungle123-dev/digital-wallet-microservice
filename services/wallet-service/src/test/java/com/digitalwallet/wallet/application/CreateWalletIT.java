package com.digitalwallet.wallet.application;

import static com.digitalwallet.wallet.WalletFixture.VND;
import static org.assertj.core.api.Assertions.assertThat;

import com.digitalwallet.wallet.Concurrently;
import com.digitalwallet.wallet.WalletIntegrationTest;
import com.digitalwallet.wallet.application.port.in.CreateWalletUseCase;
import com.digitalwallet.wallet.application.port.in.WalletView;
import com.digitalwallet.wallet.domain.WalletStatus;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@WalletIntegrationTest
class CreateWalletIT {

    @Autowired private CreateWalletUseCase createWallet;
    @Autowired private JdbcClient jdbc;

    private final UUID userId = UUID.randomUUID();

    @Test
    void createsEmptyWalletWithBothLedgerAccounts() {
        WalletView wallet = createWallet.create(userId, VND);

        assertThat(wallet).isEqualTo(new WalletView(wallet.id(), WalletStatus.ACTIVE, "VND", 0, 0));
        assertThat(accountTypesOf(wallet.id()))
                .containsExactlyInAnyOrder("USER_AVAILABLE", "USER_HELD");
    }

    @Test
    void simultaneousCallsShareOneWallet() throws Exception {
        Callable<WalletView> create = () -> createWallet.create(userId, VND);

        List<WalletView> wallets = Concurrently.run(Collections.nCopies(20, create));

        assertThat(wallets).hasSize(20).containsOnly(wallets.getFirst());
        assertThat(accountTypesOf(wallets.getFirst().id())).hasSize(2);
    }

    private List<String> accountTypesOf(UUID walletId) {
        return jdbc.sql("SELECT type FROM ledger_accounts WHERE wallet_id = :walletId")
                .param("walletId", walletId)
                .query(String.class)
                .list();
    }
}
