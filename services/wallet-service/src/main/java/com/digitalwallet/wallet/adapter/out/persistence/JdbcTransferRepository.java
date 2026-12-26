package com.digitalwallet.wallet.adapter.out.persistence;

import com.digitalwallet.wallet.application.port.in.TransferView;
import com.digitalwallet.wallet.application.port.out.TransferRepository;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
