package com.digitalwallet.wallet;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/** Stands in for identity-service: publishes a JWKS and signs tokens with its key. */
public class TestIdentity implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String ISSUER = "http://identity.test";
    private static final RSAKey KEY = newKey();
    private static final HttpServer JWKS_SERVER = startJwksServer();

    /** An initializer, because Spring Boot reads these properties before any bean exists. */
    @Override
    public void initialize(ConfigurableApplicationContext context) {
        String jwksUri = "http://localhost:" + JWKS_SERVER.getAddress().getPort() + "/jwks";
        TestPropertyValues.of("IDENTITY_ISSUER_URI=" + ISSUER, "IDENTITY_JWKS_URI=" + jwksUri)
                .applyTo(context);
    }

    public static String userToken(UUID userId) {
        return token(claims ->
                claims.subject(userId.toString())
                        .claim("token_use", "access")
                        .claim("roles", List.of("USER")));
    }

    public static String serviceToken(String scope) {
        return token(claims ->
                claims.subject("payment-service")
                        .claim("token_use", "service")
                        .claim("scope", scope));
    }

    /** A token that is valid unless the customizer breaks it. */
    public static String token(Consumer<JWTClaimsSet.Builder> customizer) {
        return sign(KEY, customizer);
    }

    public static String tokenSignedByStranger(UUID userId) {
        return sign(newKey(), claims -> claims.subject(userId.toString()));
    }

    private static String sign(RSAKey key, Consumer<JWTClaimsSet.Builder> customizer) {
        JWTClaimsSet.Builder claims =
                new JWTClaimsSet.Builder()
                        .issuer(ISSUER)
                        .audience("digital-wallet")
                        .expirationTime(Date.from(Instant.now().plusSeconds(300)));
        customizer.accept(claims);
        SignedJWT jwt =
                new SignedJWT(
                        new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                        claims.build());
        try {
            jwt.sign(new RSASSASigner(key));
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
        return jwt.serialize();
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static HttpServer startJwksServer() {
        byte[] body = new JWKSet(KEY).toString().getBytes(StandardCharsets.UTF_8);
        try {
            HttpServer server =
                    HttpServer.create(
                            new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext(
                    "/jwks",
                    exchange -> {
                        try (exchange) {
                            exchange.sendResponseHeaders(200, body.length);
                            exchange.getResponseBody().write(body);
                        }
                    });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
