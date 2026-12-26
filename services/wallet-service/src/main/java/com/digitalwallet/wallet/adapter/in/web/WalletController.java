package com.digitalwallet.wallet.adapter.in.web;

import com.digitalwallet.wallet.application.port.in.WalletQueries;
import com.digitalwallet.wallet.application.port.in.WalletView;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** VND is the only currency a user can hold for now, so the path does not name one. */
@RestController
@RequestMapping("/v1/wallets/me")
class WalletController {

    private static final Currency VND = Currency.getInstance("VND");

    private final WalletQueries queries;

    WalletController(WalletQueries queries) {
        this.queries = queries;
    }

    @GetMapping
    WalletView wallet(@AuthenticationPrincipal Jwt jwt) {
        return queries.walletOf(UUID.fromString(jwt.getSubject()), VND);
    }

    @GetMapping("/entries")
    EntryPageResponse entries(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit,
            @RequestParam Optional<EntryCursor> cursor) {
        UUID userId = UUID.fromString(jwt.getSubject());
        long beforeEntryId = cursor.orElse(EntryCursor.NEWEST).entryId();
        return EntryPageResponse.of(queries.entriesOf(userId, VND, beforeEntryId, limit));
    }
}
