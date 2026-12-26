package com.digitalwallet.wallet.application.port.in;

import java.util.Currency;
import java.util.UUID;

/** What a user may read. Anything that is not theirs is reported as not found. */
public interface WalletQueries {

    WalletView walletOf(UUID userId, Currency currency);

    /** Newest first, starting just below {@code beforeEntryId}. */
    EntryPage entriesOf(UUID userId, Currency currency, long beforeEntryId, int limit);

    TransferView transferOf(UUID userId, UUID transferId);
}
