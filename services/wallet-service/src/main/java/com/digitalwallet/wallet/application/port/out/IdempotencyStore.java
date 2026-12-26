package com.digitalwallet.wallet.application.port.out;

import com.digitalwallet.wallet.application.port.in.TransferMoneyCommand;
import com.digitalwallet.wallet.application.port.in.TransferView;
import java.util.Optional;
import java.util.UUID;

public interface IdempotencyStore {

    /**
     * Reserves the key within the current transaction. Waits while another transaction holds the
     * same key, then returns what that request produced.
     */
    Optional<EarlierRequest> claim(TransferMoneyCommand command, UUID transferId);

    /** Stores the response before commit, so nobody ever sees a claimed key without one. */
    void complete(TransferMoneyCommand command, TransferView response);

    record EarlierRequest(boolean sameContent, TransferView response) {}
}
