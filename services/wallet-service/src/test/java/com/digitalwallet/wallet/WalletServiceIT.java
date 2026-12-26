package com.digitalwallet.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Checks the wiring every later feature relies on: ports, health, accounts, timeouts, JSON. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "management.server.port=0")
@Import({WalletDatabase.class, WalletServiceIT.AmountController.class})
class WalletServiceIT {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @LocalServerPort private int applicationPort;
    @LocalManagementPort private int managementPort;
    @Autowired private JdbcClient jdbc;

    @Test
    void healthIsUpOnManagementPortWithoutDetails() throws Exception {
        for (String path : new String[] {"", "/liveness", "/readiness"}) {
            HttpResponse<String> response = get(managementPort, "/actuator/health" + path);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("\"UP\"").doesNotContain("components", "db");
        }
    }

    @Test
    void prometheusIsExposedOnManagementPort() throws Exception {
        HttpResponse<String> response = get(managementPort, "/actuator/prometheus");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("hikaricp_connections_max");
    }

    @ParameterizedTest
    @ValueSource(strings = {"env", "heapdump", "configprops", "loggers", "beans", "flyway"})
    void sensitiveActuatorEndpointsAreOff(String endpoint) throws Exception {
        assertThat(get(managementPort, "/actuator/" + endpoint).statusCode()).isEqualTo(404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/health", "/prometheus"})
    void applicationPortDoesNotServeActuator(String path) throws Exception {
        HttpResponse<String> response = get(applicationPort, "/actuator" + path);
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("RESOURCE_NOT_FOUND");
    }

    @Test
    void runtimeAccountCannotChangeTheSchema() {
        assertThat(single("SELECT current_user")).isEqualTo("wallet_app");
        assertThatThrownBy(() -> jdbc.sql("CREATE TABLE not_allowed (id int)").update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("permission denied for schema public");
    }

    @Test
    void flywayRunsAsSchemaOwner() {
        assertThat(
                        single(
                                """
                                SELECT tableowner FROM pg_tables
                                WHERE tablename = 'flyway_schema_history'
                                """))
                .isEqualTo("wallet_owner");
    }

    @Test
    void everyConnectionHasTimeouts() {
        assertThat(single("SHOW lock_timeout")).isEqualTo("3s");
        assertThat(single("SHOW statement_timeout")).isEqualTo("5s");
        assertThat(single("SHOW idle_in_transaction_session_timeout")).isEqualTo("10s");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1000.9", "1e3", "\"1000\"", "true"})
    void amountIsNeverConvertedSilently(String amount) throws Exception {
        HttpResponse<String> response = postAmount(amount);
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("VALIDATION_ERROR");
    }

    @Test
    void integerAmountIsAccepted() throws Exception {
        assertThat(postAmount("1000").body()).isEqualTo("1000");
    }

    private String single(String sql) {
        return jdbc.sql(sql).query(String.class).single();
    }

    private HttpResponse<String> postAmount(String amount)
            throws IOException, InterruptedException {
        return send(
                HttpRequest.newBuilder(uri(applicationPort, "/test/amount"))
                        .header("Content-Type", "application/json")
                        .POST(
                                HttpRequest.BodyPublishers.ofString(
                                        "{\"amount\":%s}".formatted(amount))));
    }

    private static HttpResponse<String> get(int port, String path)
            throws IOException, InterruptedException {
        return send(HttpRequest.newBuilder(uri(port, path)));
    }

    private static HttpResponse<String> send(HttpRequest.Builder request)
            throws IOException, InterruptedException {
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static URI uri(int port, String path) {
        return URI.create("http://localhost:" + port + path);
    }

    record AmountRequest(long amount) {}

    @RestController
    static class AmountController {

        @PostMapping("/test/amount")
        long amount(@RequestBody AmountRequest request) {
            return request.amount();
        }
    }
}
