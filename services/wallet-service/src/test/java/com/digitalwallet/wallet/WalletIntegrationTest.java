package com.digitalwallet.wallet;

import com.digitalwallet.wallet.adapter.in.web.ApiClient;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;

/**
 * The whole service on a real PostgreSQL. Tests share one application and one database, so each
 * creates its own users and never assumes the tables are empty.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0", "wallet.invariant-check.initial-delay=1h"})
@AutoConfigureMockMvc
@AutoConfigureTracing
@Import({WalletDatabase.class, WalletFixture.class, ApiClient.class})
@ContextConfiguration(initializers = TestIdentity.class)
public @interface WalletIntegrationTest {}
