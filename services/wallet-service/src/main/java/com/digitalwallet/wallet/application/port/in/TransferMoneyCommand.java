package com.digitalwallet.wallet.application.port.in;

import com.digitalwallet.wallet.domain.Money;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record TransferMoneyCommand(
        UUID fromUserId,
        UUID toUserId,
        Money money,
        @Nullable String note,
        String idempotencyKey) {}
