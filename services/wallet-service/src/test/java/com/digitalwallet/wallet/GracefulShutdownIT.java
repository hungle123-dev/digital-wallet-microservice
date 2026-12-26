package com.digitalwallet.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Starts the application itself, because the test has to stop it. */
class GracefulShutdownIT {

    private static final int TIMEOUT_SECONDS = 10;

    @Test
    void requestInFlightCompletesWhenServiceStops() throws Exception {
        CompletableFuture<HttpResponse<String>> response;
        try (ConfigurableApplicationContext application = start()) {
            response =
                    callSlowEndpoint(application.getEnvironment().getProperty("local.server.port"));
            assertThat(await(application.getBean(SlowController.class).started)).isTrue();
        }

        assertThat(response.get(TIMEOUT_SECONDS, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
    }

    private static ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(
                        WalletServiceApplication.class, WalletDatabase.class, SlowController.class)
                .initializers(new TestIdentity())
                .run("--server.port=0", "--management.server.port=0");
    }

    private static CompletableFuture<HttpResponse<String>> callSlowEndpoint(String port) {
        URI uri = URI.create("http://localhost:" + port + "/v1/slow");
        String token = TestIdentity.userToken(UUID.randomUUID());
        return HttpClient.newHttpClient()
                .sendAsync(
                        HttpRequest.newBuilder(uri)
                                .header("Authorization", "Bearer " + token)
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
    }

    private static boolean await(CountDownLatch latch) throws InterruptedException {
        return latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    @RestController
    static class SlowController {

        private final CountDownLatch started = new CountDownLatch(1);
        private final CountDownLatch closing = new CountDownLatch(1);
        private final JdbcClient jdbc;

        SlowController(JdbcClient jdbc) {
            this.jdbc = jdbc;
        }

        @EventListener(ContextClosedEvent.class)
        void onShutdown() {
            closing.countDown();
        }

        /** Queries only after shutdown began: the connection pool must outlive the request. */
        @GetMapping("/v1/slow")
        int slow() throws InterruptedException {
            started.countDown();
            if (!await(closing)) {
                throw new IllegalStateException("shutdown never started");
            }
            return jdbc.sql("SELECT 1").query(Integer.class).single();
        }
    }
}
