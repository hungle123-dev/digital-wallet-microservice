package com.digitalwallet.wallet.domain;

public enum ErrorCode {
    RESOURCE_NOT_FOUND,
    INSUFFICIENT_BALANCE,
    LIMIT_EXCEEDED,
    WALLET_NOT_ACTIVE,
    SELF_TRANSFER_NOT_ALLOWED,
    IDEMPOTENCY_KEY_REUSED
}
