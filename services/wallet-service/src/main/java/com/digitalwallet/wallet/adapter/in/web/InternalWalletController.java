package com.digitalwallet.wallet.adapter.in.web;

import com.digitalwallet.wallet.application.port.in.CreateWalletUseCase;
import com.digitalwallet.wallet.application.port.in.WalletView;
import jakarta.validation.Valid;
import java.util.Currency;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class InternalWalletController {

    private final CreateWalletUseCase createWallet;

    InternalWalletController(CreateWalletUseCase createWallet) {
        this.createWallet = createWallet;
    }

    @PostMapping("/internal/v1/wallets")
    WalletView create(@Valid @RequestBody CreateWalletRequest request) {
        return createWallet.create(request.userId(), Currency.getInstance(request.currency()));
    }
}
