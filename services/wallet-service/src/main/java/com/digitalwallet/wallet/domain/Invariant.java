package com.digitalwallet.wallet.domain;

/** Money invariants that can be verified from stored data (docs/02-architecture/data-model.md). */
public enum Invariant {
    /** INV-1: every ledger transaction balances in a single currency. */
    BALANCED_TRANSACTIONS,
    /** INV-2: wallet balances equal the sum of their ledger entries. */
    WALLET_BALANCES,
    /** INV-8: the held balance equals the sum of active holds. */
    HELD_BALANCES
}
