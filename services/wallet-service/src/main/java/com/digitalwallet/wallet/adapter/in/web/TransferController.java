package com.digitalwallet.wallet.adapter.in.web;

import com.digitalwallet.wallet.application.port.in.TransferMoneyCommand;
import com.digitalwallet.wallet.application.port.in.TransferMoneyUseCase;
import com.digitalwallet.wallet.application.port.in.TransferOutcome;
import com.digitalwallet.wallet.application.port.in.TransferView;
import com.digitalwallet.wallet.application.port.in.WalletQueries;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/transfers")
class TransferController {

    private final TransferMoneyUseCase transferMoney;
    private final WalletQueries queries;
    private final TransferTelemetry telemetry;

    TransferController(
            TransferMoneyUseCase transferMoney,
            WalletQueries queries,
            TransferTelemetry telemetry) {
        this.transferMoney = transferMoney;
        this.queries = queries;
        this.telemetry = telemetry;
    }

    @GetMapping("/{id}")
    TransferView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return queries.transferOf(UUID.fromString(jwt.getSubject()), id);
    }

    @PostMapping
    ResponseEntity<TransferView> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") @Size(min = 16, max = 64) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        UUID fromUserId = UUID.fromString(jwt.getSubject());
        TransferMoneyCommand command = request.toCommand(fromUserId, idempotencyKey);
        TransferOutcome outcome = telemetry.observe(() -> transferMoney.transfer(command));

        TransferView transfer = outcome.transfer();
        ResponseEntity.BodyBuilder response =
                ResponseEntity.created(URI.create("/v1/transfers/" + transfer.id()));
        if (outcome.replayed()) {
            response.header("Idempotency-Replayed", "true");
        }
        return response.body(transfer);
    }
}
