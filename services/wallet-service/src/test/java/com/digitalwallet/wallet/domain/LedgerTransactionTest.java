package com.digitalwallet.wallet.domain;

import static com.digitalwallet.wallet.domain.AccountType.GATEWAY_CLEARING;
import static com.digitalwallet.wallet.domain.AccountType.USER_AVAILABLE;
import static com.digitalwallet.wallet.domain.Direction.CREDIT;
import static com.digitalwallet.wallet.domain.Direction.DEBIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LedgerTransactionTest {

    private static final UUID WALLET = UUID.randomUUID();
    private static final UUID OTHER_WALLET = UUID.randomUUID();
    private static final UUID REFERENCE = UUID.randomUUID();
    private static final Money HUNDRED = new Money(100, Currency.getInstance("VND"));

    @Test
    void topupMovesMoneyFromGatewayToWallet() {
        LedgerTransaction topup = LedgerTransaction.topup(REFERENCE, WALLET, HUNDRED);

        assertThat(topup.type()).isEqualTo(TransactionType.TOPUP);
        assertThat(topup.referenceId()).isEqualTo(REFERENCE);
        assertThat(topup.entries())
                .containsExactly(
                        new LedgerEntry(GATEWAY_CLEARING, null, DEBIT, HUNDRED),
                        new LedgerEntry(USER_AVAILABLE, WALLET, CREDIT, HUNDRED));
    }

    @Test
    void transferMovesMoneyFromSenderToReceiver() {
        LedgerTransaction transfer =
                LedgerTransaction.transfer(REFERENCE, WALLET, OTHER_WALLET, HUNDRED);

        assertThat(transfer.type()).isEqualTo(TransactionType.TRANSFER);
        assertThat(transfer.entries())
                .containsExactly(
                        new LedgerEntry(USER_AVAILABLE, WALLET, DEBIT, HUNDRED),
                        new LedgerEntry(USER_AVAILABLE, OTHER_WALLET, CREDIT, HUNDRED));
    }

    @Test
    void rejectsUnequalDebitAndCredit() {
        Money ninetyNine = new Money(99, HUNDRED.currency());

        assertRejected(List.of(debit(HUNDRED), credit(ninetyNine)));
        assertRejected(List.of(debit(HUNDRED)));
    }

    @Test
    void rejectsMixedCurrencies() {
        Money hundredUsd = new Money(100, Currency.getInstance("USD"));

        assertRejected(List.of(debit(HUNDRED), credit(hundredUsd)));
    }

    @Test
    void rejectsTransactionWithoutEntries() {
        assertRejected(List.of());
    }

    @Test
    void entriesCannotChangeAfterCreation() {
        List<LedgerEntry> entries = new ArrayList<>(List.of(debit(HUNDRED), credit(HUNDRED)));
        LedgerTransaction transaction = transactionWith(entries);

        entries.clear();

        assertThat(transaction.entries()).hasSize(2);
    }

    @Test
    void entryMustMoveMoneyOnAnAccountThatMatchesItsOwner() {
        Money zero = new Money(0, HUNDRED.currency());

        assertThatIllegalArgumentException().isThrownBy(() -> debit(zero));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LedgerEntry(USER_AVAILABLE, null, DEBIT, HUNDRED));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LedgerEntry(GATEWAY_CLEARING, WALLET, DEBIT, HUNDRED));
    }

    private static void assertRejected(List<LedgerEntry> entries) {
        assertThatIllegalArgumentException().isThrownBy(() -> transactionWith(entries));
    }

    private static LedgerTransaction transactionWith(List<LedgerEntry> entries) {
        return new LedgerTransaction(
                UUID.randomUUID(), TransactionType.TRANSFER, REFERENCE, entries);
    }

    private static LedgerEntry debit(Money money) {
        return new LedgerEntry(USER_AVAILABLE, WALLET, DEBIT, money);
    }

    private static LedgerEntry credit(Money money) {
        return new LedgerEntry(USER_AVAILABLE, OTHER_WALLET, CREDIT, money);
    }
}
