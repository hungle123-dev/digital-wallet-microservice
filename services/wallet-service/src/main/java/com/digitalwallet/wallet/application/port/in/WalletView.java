package com.digitalwallet.wallet.application.port.in;

import com.digitalwallet.wallet.domain.WalletStatus;
import java.util.UUID;

public record WalletView(
        UUID id, WalletStatus status, String currency, long availableBalance, long heldBalance) {}
