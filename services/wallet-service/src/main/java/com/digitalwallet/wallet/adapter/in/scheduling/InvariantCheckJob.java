package com.digitalwallet.wallet.adapter.in.scheduling;

import com.digitalwallet.wallet.application.port.in.CheckInvariantsUseCase;
import com.digitalwallet.wallet.domain.Invariant;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Only reads, so it is harmless when several instances run it. */
@Component
class InvariantCheckJob {

    private static final Logger log = LoggerFactory.getLogger(InvariantCheckJob.class);

    private final CheckInvariantsUseCase checkInvariants;
    private volatile Map<Invariant, Long> violations = Map.of();

    InvariantCheckJob(CheckInvariantsUseCase checkInvariants, MeterRegistry meters) {
        this.checkInvariants = checkInvariants;
        for (Invariant invariant : Invariant.values()) {
            Gauge.builder("wallet.invariant.violations", () -> latest(invariant))
                    .tag("invariant", invariant.name())
                    .register(meters);
        }
    }

    @Scheduled(
            initialDelayString = "${wallet.invariant-check.initial-delay}",
            fixedDelayString = "${wallet.invariant-check.interval}")
    void run() {
        violations = Map.of();
        violations = checkInvariants.countViolations();
        violations.forEach(InvariantCheckJob::report);
    }

    /** NaN rather than zero: "not checked" must never look like "nothing wrong". */
    private double latest(Invariant invariant) {
        Long count = violations.get(invariant);
        return count == null ? Double.NaN : count;
    }

    private static void report(Invariant invariant, long count) {
        if (count > 0) {
            log.error("Invariant {} is violated by {} rows, see RB-01", invariant, count);
        }
    }
}
