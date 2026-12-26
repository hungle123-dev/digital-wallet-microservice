package com.digitalwallet.wallet.application.service;

import com.digitalwallet.wallet.application.port.out.LedgerRepository;
import com.digitalwallet.wallet.application.port.out.LedgerRepository.PostedEntry;
import com.digitalwallet.wallet.application.port.out.WalletRepository;
import com.digitalwallet.wallet.domain.LedgerEntry;
import com.digitalwallet.wallet.domain.LedgerTransaction;
import com.digitalwallet.wallet.domain.Wallet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The only place that changes wallet balances. */
@Service
class LedgerPostingService {

    private final WalletRepository wallets;
    private final LedgerRepository ledger;

    LedgerPostingService(WalletRepository wallets, LedgerRepository ledger) {
        this.wallets = wallets;
        this.ledger = ledger;
    }

    /** The caller owns the transaction and has locked every wallet the entries touch. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void post(LedgerTransaction transaction, Map<UUID, Wallet> lockedWallets) {
        List<PostedEntry> posted =
                transaction.entries().stream().map(entry -> apply(entry, lockedWallets)).toList();
        ledger.append(transaction, posted);
        lockedWallets.values().forEach(wallets::saveBalances);
    }

    private static PostedEntry apply(LedgerEntry entry, Map<UUID, Wallet> lockedWallets) {
        if (entry.walletId() == null) {
            return new PostedEntry(entry, null);
        }
        Wallet wallet = lockedWallets.get(entry.walletId());
        return new PostedEntry(entry, wallet.apply(entry));
    }
}
