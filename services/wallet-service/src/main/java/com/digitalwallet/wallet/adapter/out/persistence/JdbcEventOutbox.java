package com.digitalwallet.wallet.adapter.out.persistence;

import com.digitalwallet.wallet.application.port.in.TransferView;
import com.digitalwallet.wallet.application.port.out.EventOutbox;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** Writes the envelope described in docs/03-api/events.md. */
@Repository
class JdbcEventOutbox implements EventOutbox {

    private static final String TRANSFER_TOPIC = "wallet.transfer.v1";

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Tracer tracer;
    private final Propagator propagator;

    JdbcEventOutbox(JdbcClient jdbc, JsonMapper json, Tracer tracer, Propagator propagator) {
        this.jdbc = jdbc;
        this.json = json;
        this.tracer = tracer;
        this.propagator = propagator;
    }

    @Override
    public void transferCompleted(TransferView transfer, UUID fromUserId) {
        TransferCompleted data =
                new TransferCompleted(
                        transfer.id(),
                        fromUserId,
                        transfer.toUserId(),
                        transfer.amount(),
                        transfer.currency());
        save(
                TRANSFER_TOPIC,
                new Envelope(
                        UUID.randomUUID(),
                        "TransferCompleted",
                        1,
                        transfer.createdAt(),
                        "wallet-service",
                        transfer.id(),
                        data));
    }

    private void save(String topic, Envelope event) {
        jdbc.sql(
                        """
                        INSERT INTO outbox_events
                            (event_id, topic, message_key, headers, payload, created_at)
                        VALUES (:eventId, :topic, :key, CAST(:headers AS jsonb),
                                CAST(:payload AS jsonb), :createdAt)
                        """)
                .param("eventId", event.eventId())
                .param("topic", topic)
                .param("key", event.aggregateId().toString())
                .param("headers", json.writeValueAsString(traceHeaders()))
                .param("payload", json.writeValueAsString(event))
                .param("createdAt", event.occurredAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    /** Lets the publisher continue this trace, although it sends the event much later. */
    private Map<String, String> traceHeaders() {
        Map<String, String> headers = new HashMap<>();
        Span span = tracer.currentSpan();
        if (span != null) {
            propagator.inject(span.context(), headers, Map::put);
        }
        return headers;
    }

    private record Envelope(
            UUID eventId,
            String eventType,
            int eventVersion,
            Instant occurredAt,
            String producer,
            UUID aggregateId,
            Object data) {}

    private record TransferCompleted(
            UUID transferId, UUID fromUserId, UUID toUserId, long amount, String currency) {}
}
