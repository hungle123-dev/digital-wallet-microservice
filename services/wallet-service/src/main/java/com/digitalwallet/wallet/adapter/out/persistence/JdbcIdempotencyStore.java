package com.digitalwallet.wallet.adapter.out.persistence;

import com.digitalwallet.wallet.application.port.in.TransferMoneyCommand;
import com.digitalwallet.wallet.application.port.in.TransferView;
import com.digitalwallet.wallet.application.port.out.IdempotencyStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
class JdbcIdempotencyStore implements IdempotencyStore {

    private static final String OPERATION = "TRANSFER";

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;

    JdbcIdempotencyStore(JdbcClient jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public Optional<EarlierRequest> claim(TransferMoneyCommand command, UUID transferId) {
        int claimed =
                jdbc.sql(
                                """
                                INSERT INTO idempotency_keys
                                    (user_id, operation, idem_key, request_hash, resource_id,
                                     response_body, created_at)
                                VALUES (:userId, :operation, :key, :hash, :transferId, '{}', :now)
                                ON CONFLICT (user_id, operation, idem_key) DO NOTHING
                                """)
                        .param("userId", command.fromUserId())
                        .param("operation", OPERATION)
                        .param("key", command.idempotencyKey())
                        .param("hash", hashOf(command))
                        .param("transferId", transferId)
                        .param("now", OffsetDateTime.now(clock))
                        .update();
        return claimed == 1 ? Optional.empty() : Optional.of(findEarlier(command));
    }

    private EarlierRequest findEarlier(TransferMoneyCommand command) {
        return jdbc.sql(
                        """
                        SELECT request_hash, response_body
                        FROM idempotency_keys
                        WHERE user_id = :userId AND operation = :operation AND idem_key = :key
                        """)
                .param("userId", command.fromUserId())
                .param("operation", OPERATION)
                .param("key", command.idempotencyKey())
                .query((row, rowNumber) ->
                        new EarlierRequest(
                                row.getString("request_hash").equals(hashOf(command)),
                                json.readValue(row.getString("response_body"), TransferView.class)))
                .single();
    }

    @Override
    public void complete(TransferMoneyCommand command, TransferView response) {
        jdbc.sql(
                        """
                        UPDATE idempotency_keys
                        SET response_body = CAST(:response AS jsonb)
                        WHERE user_id = :userId AND operation = :operation AND idem_key = :key
                        """)
                .param("response", json.writeValueAsString(response))
                .param("userId", command.fromUserId())
                .param("operation", OPERATION)
                .param("key", command.idempotencyKey())
                .update();
    }

    /** The note is free text and therefore comes last, where it cannot imitate another field. */
    private static String hashOf(TransferMoneyCommand command) {
        String content =
                String.join(
                        "|",
                        command.toUserId().toString(),
                        Long.toString(command.money().amount()),
                        command.money().currency().getCurrencyCode(),
                        Objects.requireNonNullElse(command.note(), ""));
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            return HexFormat.of()
                    .formatHex(sha256.digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("every JDK provides SHA-256", exception);
        }
    }
}
