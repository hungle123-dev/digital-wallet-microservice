package com.digitalwallet.wallet.application.port.in;

/** {@code replayed} means the money moved during an earlier request with the same key. */
public record TransferOutcome(TransferView transfer, boolean replayed) {}
