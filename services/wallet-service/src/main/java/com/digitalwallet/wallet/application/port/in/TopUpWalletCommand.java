package com.digitalwallet.wallet.application.port.in;

import com.digitalwallet.wallet.domain.Money;
import java.util.UUID;

public record TopUpWalletCommand(UUID paymentId, UUID userId, Money money) {}
