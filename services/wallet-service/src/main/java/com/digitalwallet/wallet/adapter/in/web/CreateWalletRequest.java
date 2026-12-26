package com.digitalwallet.wallet.adapter.in.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

record CreateWalletRequest(
        @NotNull UUID userId, @NotNull @Pattern(regexp = "VND") String currency) {}
