package com.digitalwallet.wallet.application.port.in;

import java.util.Currency;
import java.util.UUID;

public interface CreateWalletUseCase {

    /** Returns the existing wallet when the user already has one in this currency. */
    WalletView create(UUID userId, Currency currency);
}
