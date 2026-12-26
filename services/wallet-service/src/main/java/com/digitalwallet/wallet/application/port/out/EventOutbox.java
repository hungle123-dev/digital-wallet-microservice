package com.digitalwallet.wallet.application.port.out;

import com.digitalwallet.wallet.application.port.in.TransferView;
import java.util.UUID;

/** Events are stored in the current transaction and published later (ADR-0005). */
public interface EventOutbox {

    void transferCompleted(TransferView transfer, UUID fromUserId);
}
