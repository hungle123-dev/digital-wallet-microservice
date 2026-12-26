package com.digitalwallet.wallet.application.service;

import com.digitalwallet.wallet.application.port.in.EntryPage;
import com.digitalwallet.wallet.application.port.in.EntryView;
import com.digitalwallet.wallet.application.port.in.TransferView;
import com.digitalwallet.wallet.application.port.in.WalletQueries;
import com.digitalwallet.wallet.application.port.in.WalletView;
import com.digitalwallet.wallet.application.port.out.LedgerRepository;
import com.digitalwallet.wallet.application.port.out.TransferRepository;
import com.digitalwallet.wallet.application.port.out.WalletRepository;
import com.digitalwallet.wallet.domain.BusinessException;
import com.digitalwallet.wallet.domain.ErrorCode;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
class WalletQueryService implements WalletQueries {

    private final WalletRepository wallets;
    private final LedgerRepository ledger;
    private final TransferRepository transfers;

    WalletQueryService(
            WalletRepository wallets, LedgerRepository ledger, TransferRepository transfers) {
        this.wallets = wallets;
        this.ledger = ledger;
        this.transfers = transfers;
    }

    @Override
    public WalletView walletOf(UUID userId, Currency currency) {
        return wallets.findByUser(userId, currency).orElseThrow(WalletQueryService::notFound);
    }

    @Override
    public EntryPage entriesOf(UUID userId, Currency currency, long beforeEntryId, int limit) {
        UUID walletId =
                wallets.findIdByUser(userId, currency).orElseThrow(WalletQueryService::notFound);
        // One extra row tells whether another page exists.
        List<EntryView> entries = ledger.findEntries(walletId, beforeEntryId, limit + 1);
        boolean hasMore = entries.size() > limit;
        return new EntryPage(hasMore ? entries.subList(0, limit) : entries, hasMore);
    }

    @Override
    public TransferView transferOf(UUID userId, UUID transferId) {
        return transfers
                .findByIdAndParty(transferId, userId)
                .orElseThrow(WalletQueryService::notFound);
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
    }
}
