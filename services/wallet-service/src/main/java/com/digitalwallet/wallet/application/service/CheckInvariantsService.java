package com.digitalwallet.wallet.application.service;

import com.digitalwallet.wallet.application.port.in.CheckInvariantsUseCase;
import com.digitalwallet.wallet.application.port.out.LedgerAudit;
import com.digitalwallet.wallet.domain.Invariant;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CheckInvariantsService implements CheckInvariantsUseCase {

    private final LedgerAudit audit;

    CheckInvariantsService(LedgerAudit audit) {
        this.audit = audit;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Invariant, Long> countViolations() {
        Map<Invariant, Long> violations = new EnumMap<>(Invariant.class);
        for (Invariant invariant : Invariant.values()) {
            violations.put(invariant, audit.countViolations(invariant));
        }
        return violations;
    }
}
