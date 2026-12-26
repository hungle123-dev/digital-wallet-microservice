package com.digitalwallet.wallet.adapter.in.web;

import static com.digitalwallet.wallet.adapter.in.web.ApiClient.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import com.digitalwallet.wallet.TestIdentity;
import com.digitalwallet.wallet.WalletFixture;
import com.digitalwallet.wallet.WalletIntegrationTest;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WalletIntegrationTest
class TransferApiIT {

    private static final String TRANSFERS = "/v1/transfers";
    private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

    @Autowired private ApiClient api;
    @Autowired private WalletFixture wallets;
    @Autowired private JdbcClient jdbc;
    @Autowired private MeterRegistry meters;

    private final String key = UUID.randomUUID().toString();
    private UUID sender;
    private UUID receiver;

    @BeforeEach
    void createWallets() {
        sender = wallets.userWithBalance(100_000);
        receiver = wallets.userWithBalance(0);
    }

    @Test
    void createsTransferAndReplaysItWithTheSameBody() throws Exception {
        MvcTestResult first = transfer(body("30000", "\"Tiền ăn trưa\""));
        MvcTestResult second = transfer(body("30000", "\"Tiền ăn trưa\""));

        assertThat(first)
                .hasStatus(201)
                .doesNotContainHeader("Idempotency-Replayed")
                .hasHeader(
                        HttpHeaders.CACHE_CONTROL, "no-cache, no-store, max-age=0, must-revalidate")
                .bodyJson()
                .isLenientlyEqualTo(
                        """
                        {"status":"COMPLETED","toUserId":"%s","amount":30000,"currency":"VND",
                         "note":"Tiền ăn trưa"}
                        """
                                .formatted(receiver));
        assertThat(first)
                .bodyJson()
                .extractingPath("$.id")
                .asString()
                .satisfies(id ->
                        assertThat(first).hasHeader(HttpHeaders.LOCATION, "/v1/transfers/" + id));
        assertThat(second).hasStatus(201).hasHeader("Idempotency-Replayed", "true");
        assertThat(second.getResponse().getContentAsByteArray())
                .isEqualTo(first.getResponse().getContentAsByteArray());
        assertThat(wallets.balanceOf(sender)).isEqualTo(70_000);
    }

    @Test
    void reportsEachRejection() {
        assertProblem(transfer(body("100001", "null")), 422, "INSUFFICIENT_BALANCE");
        assertProblem(transfer(body("20000001", "null")), 422, "LIMIT_EXCEEDED");
        assertProblem(transfer(body(sender, "30000", "null")), 422, "SELF_TRANSFER_NOT_ALLOWED");
        assertProblem(
                transfer(body(UUID.randomUUID(), "30000", "null")), 404, "RESOURCE_NOT_FOUND");
        wallets.freeze(receiver);
        assertProblem(transfer(body("30000", "null")), 422, "WALLET_NOT_ACTIVE");
    }

    @Test
    void rejectsReusedKey() {
        transfer(body("30000", "null"));

        assertProblem(transfer(body("30001", "null")), 422, "IDEMPOTENCY_KEY_REUSED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1000.9", "1e3", "\"1000\"", "null", "9007199254740992"})
    void rejectsInvalidAmount(String amount) {
        assertProblem(transfer(body(amount, "null")), 400, "VALIDATION_ERROR");
        assertThat(wallets.balanceOf(sender)).isEqualTo(100_000);
    }

    @Test
    void rejectsInvalidNote() {
        String nulCharacter = "\"a\\u0000b\"";
        String tooLong = "\"" + "x".repeat(141) + "\"";

        assertProblem(transfer(body("30000", nulCharacter)), 400, "VALIDATION_ERROR");
        assertProblem(transfer(body("30000", tooLong)), 400, "VALIDATION_ERROR");
    }

    @Test
    void requiresIdempotencyKeyOfReasonableLength() {
        String token = TestIdentity.userToken(sender);
        String body = body("30000", "null");

        assertProblem(api.post(TRANSFERS, token, body), 400, "VALIDATION_ERROR");
        assertProblem(
                api.post(TRANSFERS, token, Map.of("Idempotency-Key", "short"), body),
                400,
                "VALIDATION_ERROR");
    }

    @Test
    void answers503WhenTheWalletStaysLocked() throws Exception {
        double timeoutsBefore = meters.counter("wallet.lock.timeouts").count();
        try (var _ = wallets.lock(sender)) {
            assertProblem(transfer(body("30000", "null")), 503, "SERVICE_UNAVAILABLE");
        }
        assertThat(meters.counter("wallet.lock.timeouts").count()).isEqualTo(timeoutsBefore + 1);
        assertThat(transfer(body("30000", "null"))).hasStatus(201);
    }

    @Test
    void countsTransfersByOutcome() {
        long completedBefore = count("completed", "NONE");
        long replayedBefore = count("replayed", "NONE");
        long rejectedBefore = count("rejected", "IDEMPOTENCY_KEY_REUSED");

        transfer(body("30000", "null"));
        transfer(body("30000", "null"));
        transfer(body("30001", "null"));

        assertThat(count("completed", "NONE")).isEqualTo(completedBefore + 1);
        assertThat(count("replayed", "NONE")).isEqualTo(replayedBefore + 1);
        assertThat(count("rejected", "IDEMPOTENCY_KEY_REUSED")).isEqualTo(rejectedBefore + 1);
    }

    private long count(String outcome, String code) {
        return meters.timer("wallet.transfers", "outcome", outcome, "code", code).count();
    }

    @Test
    void eventContinuesTheTraceOfTheRequest() {
        String traceparent = "00-" + TRACE_ID + "-00f067aa0ba902b7-01";

        api.post(
                TRANSFERS,
                TestIdentity.userToken(sender),
                Map.of("Idempotency-Key", key, "traceparent", traceparent),
                body("30000", "null"));

        assertThat(eventTraceparent()).startsWith("00-" + TRACE_ID + "-");
    }

    private String eventTraceparent() {
        return jdbc.sql(
                        """
                        SELECT headers ->> 'traceparent' FROM outbox_events
                        WHERE payload -> 'data' ->> 'fromUserId' = CAST(:sender AS text)
                        """)
                .param("sender", sender)
                .query(String.class)
                .single();
    }

    private MvcTestResult transfer(String body) {
        return api.post(
                TRANSFERS, TestIdentity.userToken(sender), Map.of("Idempotency-Key", key), body);
    }

    private String body(String amount, String note) {
        return body(receiver, amount, note);
    }

    private static String body(UUID toUserId, String amount, String note) {
        return """
        {"toUserId":"%s","amount":%s,"currency":"VND","note":%s}
        """
                .formatted(toUserId, amount, note);
    }
}
