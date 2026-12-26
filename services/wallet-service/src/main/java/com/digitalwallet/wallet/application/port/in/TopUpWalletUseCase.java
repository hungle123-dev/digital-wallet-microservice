package com.digitalwallet.wallet.application.port.in;

public interface TopUpWalletUseCase {

    /** Credits a payment once, however many times it is called. */
    void topUp(TopUpWalletCommand command);
}
