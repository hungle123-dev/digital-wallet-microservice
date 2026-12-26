package com.digitalwallet.wallet.application.service;

import com.digitalwallet.wallet.application.port.in.TopUpWalletCommand;
import com.digitalwallet.wallet.application.port.in.TopUpWalletUseCase;
import com.digitalwallet.wallet.application.port.out.LedgerRepository;
import com.digitalwallet.wallet.application.port.out.WalletRepository;
import com.digitalwallet.wallet.domain.BusinessException;
import com.digitalwallet.wallet.domain.ErrorCode;
import com.digitalwallet.wallet.domain.LedgerTransaction;
import com.digitalwallet.wallet.domain.TransactionType;
import com.digitalwallet.wallet.domain.Wallet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A frozen wallet is still credited (BR-07), because the user has already paid. */
@Service
class TopUpWalletService implements TopUpWalletUseCase {

    private final WalletRepository wallets;
    private final LedgerRepository ledger;
    private final LedgerPostingService posting;

    TopUpWalletService(
            WalletRepository wallets, LedgerRepository ledger, LedgerPostingService posting) {
        this.wallets = wallets;
        this.ledger = ledger;
        this.posting = posting;
    }

    @Override
    @Transactional
    public void topUp(TopUpWalletCommand command) {
        UUID walletId =
                wallets.findIdByUser(command.userId(), command.money().currency())
                        .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        LedgerTransaction topup =
                LedgerTransaction.topup(command.paymentId(), walletId, command.money());

        // Repeated calls queue on the wallet lock, so the lookup below sees what the first wrote.
        Map<UUID, Wallet> locked = wallets.lockAll(List.of(walletId));
        Optional<LedgerTransaction> earlier =
                ledger.find(TransactionType.TOPUP, command.paymentId());
        if (earlier.isPresent()) {
            requireSameContent(earlier.get(), topup);
            return;
        }
        posting.post(topup, locked);
    }

    private static void requireSameContent(LedgerTransaction earlier, LedgerTransaction repeated) {
        if (!earlier.entries().equals(repeated.entries())) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
    }
}
