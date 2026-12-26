package com.digitalwallet.wallet.application.port.in;

import com.digitalwallet.wallet.domain.TransferStatus;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record TransferView(
        UUID id,
        TransferStatus status,
        UUID fromUserId,
        UUID toUserId,
        long amount,
        String currency,
        @Nullable String note,
        Instant createdAt) {}
