package com.digitalwallet.wallet.application.port.out;

import com.digitalwallet.wallet.application.port.in.EntryView;
import com.digitalwallet.wallet.domain.LedgerEntry;
import com.digitalwallet.wallet.domain.LedgerTransaction;
import com.digitalwallet.wallet.domain.Money;
import com.digitalwallet.wallet.domain.TransactionType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface LedgerRepository {

    void append(LedgerTransaction transaction, List<PostedEntry> entries);

    Optional<LedgerTransaction> find(TransactionType type, UUID referenceId);

    /** Changes of the available balance with a smaller id, newest first. */
    List<EntryView> findEntries(UUID walletId, long beforeEntryId, int count);

    /** {@code balanceAfter} is null for system accounts, whose balance is never stored. */
    record PostedEntry(LedgerEntry entry, @Nullable Money balanceAfter) {}
}
