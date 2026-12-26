package com.digitalwallet.wallet.application.port.in;

import com.digitalwallet.wallet.domain.Invariant;
import java.util.Map;

public interface CheckInvariantsUseCase {

    /** Number of violations of every invariant, zeros included. */
    Map<Invariant, Long> countViolations();
}
