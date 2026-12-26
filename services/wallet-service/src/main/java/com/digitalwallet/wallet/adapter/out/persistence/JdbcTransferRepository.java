package com.digitalwallet.wallet.adapter.out.persistence;

import com.digitalwallet.wallet.application.port.in.TransferView;
import com.digitalwallet.wallet.application.port.out.TransferRepository;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTransferRepository implements TransferRepository {

    private final JdbcClient jdbc;

    JdbcTransferRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(
            TransferView transfer, UUID fromWalletId, UUID toWalletId, LocalDate businessDate) {
        jdbc.sql(
                        """
                        INSERT INTO transfers
                            (id, from_wallet_id, to_wallet_id, amount, currency, note, status,
                             business_date, created_at)
                        VALUES (:id, :from, :to, :amount, :currency, :note, :status,
                                :businessDate, :createdAt)
                        """)
                .param("id", transfer.id())
                .param("from", fromWalletId)
                .param("to", toWalletId)
                .param("amount", transfer.amount())
                .param("currency", transfer.currency())
                .param("note", transfer.note())
                .param("status", transfer.status().name())
                .param("businessDate", businessDate)
                .param("createdAt", transfer.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<TransferView> findByIdAndParty(UUID transferId, UUID userId) {
        return jdbc.sql(
                        """
                        SELECT t.id, t.status, sender.user_id AS from_user_id,
                               receiver.user_id AS to_user_id, t.amount, t.currency, t.note,
                               t.created_at
                        FROM transfers t
                        JOIN wallets sender ON sender.id = t.from_wallet_id
                        JOIN wallets receiver ON receiver.id = t.to_wallet_id
                        WHERE t.id = :transferId AND :userId IN (sender.user_id, receiver.user_id)
                        """)
                .param("transferId", transferId)
                .param("userId", userId)
                .query(TransferView.class)
                .optional();
    }

    /** Reversed transfers still count (BR-09), so the status is deliberately not filtered. */
    @Override
    public long totalSentOn(LocalDate businessDate, UUID fromWalletId) {
        return jdbc.sql(
                        """
                        SELECT coalesce(sum(amount), 0)
                        FROM transfers
                        WHERE from_wallet_id = :from AND business_date = :businessDate
                        """)
                .param("from", fromWalletId)
                .param("businessDate", businessDate)
                .query(Long.class)
                .single();
    }
}
