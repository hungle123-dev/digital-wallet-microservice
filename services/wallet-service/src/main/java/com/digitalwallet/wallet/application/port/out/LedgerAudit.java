package com.digitalwallet.wallet.application.port.out;

import com.digitalwallet.wallet.domain.Invariant;

public interface LedgerAudit {

    /** Number of rows that break the invariant; zero means the data is sound. */
    long countViolations(Invariant invariant);
}
