package com.digitalwallet.wallet.application.port.in;

public interface TransferMoneyUseCase {

    /** Moves the money at most once per user and idempotency key. */
    TransferOutcome transfer(TransferMoneyCommand command);
}
