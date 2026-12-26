package com.digitalwallet.wallet.config;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

    /** Actuator listens on its own port, which only the internal network can reach. */
    @Bean
    @Order(1)
    SecurityFilterChain managementSecurity(HttpSecurity http) {
        return http.securityMatcher(EndpointRequest.toAnyEndpoint())
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                .build();
    }

    /** CSRF protection is off because no request is authenticated by a cookie. */
    @Bean
    @Order(2)
    SecurityFilterChain apiSecurity(HttpSecurity http, SecurityProblemHandler problems) {
        return http.csrf(CsrfConfigurer::disable)
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests ->
                        requests.requestMatchers(HttpMethod.POST, "/internal/v1/wallets")
                                .hasAuthority("SCOPE_wallet.wallets.write")
                                .requestMatchers(HttpMethod.POST, "/internal/v1/topups")
                                .hasAuthority("SCOPE_wallet.topups.write")
                                .requestMatchers("/v1/**")
                                .hasRole("USER")
                                .anyRequest()
                                .denyAll())
                .oauth2ResourceServer(server ->
                        server.authenticationEntryPoint(problems)
                                .accessDeniedHandler(problems)
                                .jwt(jwt ->
                                        jwt.jwtAuthenticationConverter(authenticationConverter())))
                .build();
    }

    private static JwtAuthenticationConverter authenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(SecurityConfiguration::authoritiesOf);
        return converter;
    }

    /**
     * All token kinds share one key set, so {@code token_use} decides what a token may do. A
     * step-up token, or one of an unknown kind, grants nothing.
     */
    private static Collection<GrantedAuthority> authoritiesOf(Jwt jwt) {
        return switch (jwt.getClaimAsString("token_use")) {
            case "access" -> authorities("ROLE_", jwt.getClaimAsStringList("roles"));
            case "service" -> authorities("SCOPE_", scopesOf(jwt));
            case null, default -> List.of();
        };
    }

    private static List<String> scopesOf(Jwt jwt) {
        String scope = jwt.getClaimAsString("scope");
        return scope == null ? List.of() : List.of(scope.split(" "));
    }

    private static List<GrantedAuthority> authorities(
            String prefix, @Nullable List<String> values) {
        return Stream.ofNullable(values)
                .flatMap(List::stream)
                .<GrantedAuthority>map(value -> new SimpleGrantedAuthority(prefix + value))
                .toList();
    }
}
