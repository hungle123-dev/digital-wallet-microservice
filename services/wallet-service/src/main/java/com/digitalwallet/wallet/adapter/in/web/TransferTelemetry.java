package com.digitalwallet.wallet.adapter.in.web;

import com.digitalwallet.wallet.application.port.in.TransferOutcome;
import com.digitalwallet.wallet.domain.BusinessException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** One metric and one log line per transfer request, measured around the whole transaction. */
@Component
class TransferTelemetry {

    private static final Logger log = LoggerFactory.getLogger(TransferTelemetry.class);
    private static final String NO_CODE = "NONE";

    private final MeterRegistry meters;

    TransferTelemetry(MeterRegistry meters) {
        this.meters = meters;
    }

    TransferOutcome observe(Supplier<TransferOutcome> transfer) {
        Timer.Sample sample = Timer.start(meters);
        try {
            TransferOutcome outcome = transfer.get();
            String result = outcome.replayed() ? "replayed" : "completed";
            stop(sample, result, NO_CODE);
            log.atInfo()
                    .addKeyValue("transferId", outcome.transfer().id())
                    .log("Transfer {}", result);
            return outcome;
        } catch (BusinessException rejection) {
            stop(sample, "rejected", rejection.code().name());
            log.info("Transfer rejected: {}", rejection.code());
            throw rejection;
        } catch (RuntimeException failure) {
            stop(sample, "failed", NO_CODE);
            throw failure;
        }
    }

    private void stop(Timer.Sample sample, String outcome, String code) {
        sample.stop(meters.timer("wallet.transfers", "outcome", outcome, "code", code));
    }
}
