package com.digitalwallet.wallet.adapter.in.web;

import com.digitalwallet.wallet.application.port.in.TopUpWalletUseCase;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class InternalTopUpController {

    private final TopUpWalletUseCase topUpWallet;

    InternalTopUpController(TopUpWalletUseCase topUpWallet) {
        this.topUpWallet = topUpWallet;
    }

    @PostMapping("/internal/v1/topups")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void topUp(@Valid @RequestBody TopUpRequest request) {
        topUpWallet.topUp(request.toCommand());
    }
}
