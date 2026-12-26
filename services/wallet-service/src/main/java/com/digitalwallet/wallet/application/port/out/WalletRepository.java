package com.digitalwallet.wallet.application.port.out;

import com.digitalwallet.wallet.application.port.in.WalletView;
import com.digitalwallet.wallet.domain.Wallet;
import java.util.Collection;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface WalletRepository {

    /** Creates the wallet with its ledger accounts, or does nothing when it already exists. */
    void createIfAbsent(UUID userId, Currency currency);

    Optional<WalletView> findByUser(UUID userId, Currency currency);

    Optional<UUID> findIdByUser(UUID userId, Currency currency);

    /** Locks the wallets in ascending id order and returns the state read after locking. */
    Map<UUID, Wallet> lockAll(Collection<UUID> walletIds);

    void saveBalances(Wallet wallet);
}
