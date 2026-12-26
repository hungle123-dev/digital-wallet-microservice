package com.digitalwallet.wallet.application.service;

import com.digitalwallet.wallet.application.port.in.CreateWalletUseCase;
import com.digitalwallet.wallet.application.port.in.WalletView;
import com.digitalwallet.wallet.application.port.out.WalletRepository;
import java.util.Currency;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CreateWalletService implements CreateWalletUseCase {

    private final WalletRepository wallets;

    CreateWalletService(WalletRepository wallets) {
        this.wallets = wallets;
    }

    @Override
    @Transactional
    public WalletView create(UUID userId, Currency currency) {
        wallets.createIfAbsent(userId, currency);
        return wallets.findByUser(userId, currency).orElseThrow();
    }
}
