package com.digitalwallet.wallet.application.service;

import com.digitalwallet.wallet.application.port.in.TransferMoneyCommand;
import com.digitalwallet.wallet.application.port.in.TransferMoneyUseCase;
import com.digitalwallet.wallet.application.port.in.TransferOutcome;
import com.digitalwallet.wallet.application.port.in.TransferView;
import com.digitalwallet.wallet.application.port.out.EventOutbox;
import com.digitalwallet.wallet.application.port.out.IdempotencyStore;
import com.digitalwallet.wallet.application.port.out.IdempotencyStore.EarlierRequest;
import com.digitalwallet.wallet.application.port.out.TransferRepository;
import com.digitalwallet.wallet.application.port.out.WalletRepository;
import com.digitalwallet.wallet.domain.BusinessException;
import com.digitalwallet.wallet.domain.ErrorCode;
import com.digitalwallet.wallet.domain.LedgerTransaction;
import com.digitalwallet.wallet.domain.Money;
import com.digitalwallet.wallet.domain.TransferStatus;
import com.digitalwallet.wallet.domain.Wallet;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TransferMoneyService implements TransferMoneyUseCase {

    private final IdempotencyStore idempotency;
    private final WalletRepository wallets;
    private final TransferRepository transfers;
    private final LedgerPostingService posting;
    private final EventOutbox outbox;
    private final TransferLimits limits;
    private final BusinessCalendar calendar;
    private final Clock clock;

    TransferMoneyService(
            IdempotencyStore idempotency,
            WalletRepository wallets,
            TransferRepository transfers,
            LedgerPostingService posting,
            EventOutbox outbox,
            TransferLimits limits,
            BusinessCalendar calendar,
            Clock clock) {
        this.idempotency = idempotency;
        this.wallets = wallets;
        this.transfers = transfers;
        this.posting = posting;
        this.outbox = outbox;
        this.limits = limits;
        this.calendar = calendar;
        this.clock = clock;
    }

    /** A rejection rolls everything back, the claimed key included, so a retry starts afresh. */
    @Override
    @Transactional
    public TransferOutcome transfer(TransferMoneyCommand command) {
        UUID transferId = UUID.randomUUID();
        Optional<EarlierRequest> earlier = idempotency.claim(command, transferId);
        if (earlier.isPresent()) {
            return replay(earlier.get());
        }
        TransferView transfer = execute(command, transferId);
        idempotency.complete(command, transfer);
        return new TransferOutcome(transfer, false);
    }

    private static TransferOutcome replay(EarlierRequest earlier) {
        if (!earlier.sameContent()) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
        return new TransferOutcome(earlier.response(), true);
    }

    private TransferView execute(TransferMoneyCommand command, UUID transferId) {
        if (command.fromUserId().equals(command.toUserId())) {
            throw new BusinessException(ErrorCode.SELF_TRANSFER_NOT_ALLOWED);
        }
        Money money = command.money();
        UUID from = walletIdOf(command.fromUserId(), money.currency());
        UUID to = walletIdOf(command.toUserId(), money.currency());

        // Status, balances and the daily total are only trustworthy once both rows are locked.
        Map<UUID, Wallet> locked = wallets.lockAll(List.of(from, to));
        locked.values().forEach(Wallet::requireActive);
        LocalDate today = calendar.today();
        requireWithinLimits(money, transfers.totalSentOn(today, from));

        TransferView transfer = completedTransfer(transferId, command);
        transfers.insert(transfer, from, to, today);
        posting.post(LedgerTransaction.transfer(transferId, from, to, money), locked);
        outbox.transferCompleted(transfer);
        return transfer;
    }

    private UUID walletIdOf(UUID userId, Currency currency) {
        return wallets.findIdByUser(userId, currency)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private void requireWithinLimits(Money money, long sentToday) {
        if (!limits.allow(money.amount(), sentToday)) {
            throw new BusinessException(ErrorCode.LIMIT_EXCEEDED);
        }
    }

    private TransferView completedTransfer(UUID transferId, TransferMoneyCommand command) {
        return new TransferView(
                transferId,
                TransferStatus.COMPLETED,
                command.fromUserId(),
                command.toUserId(),
                command.money().amount(),
                command.money().currency().getCurrencyCode(),
                command.note(),
                clock.instant());
    }
}
