package com.digitalwallet.wallet.application.port.out;

import com.digitalwallet.wallet.application.port.in.TransferView;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface TransferRepository {

    void insert(TransferView transfer, UUID fromWalletId, UUID toWalletId, LocalDate businessDate);

    Optional<TransferView> findByIdAndParty(UUID transferId, UUID userId);

    /** Reliable only while the caller holds the lock on that wallet. */
    long totalSentOn(LocalDate businessDate, UUID fromWalletId);
}
