package com.leavedesk.security.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/** Stateless JWT security for local test tokens; the real issuer is decided later. */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final int MIN_HS256_KEY_BYTES = 32;
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String KEY_ERROR_MESSAGE =
            "leavedesk.security.jwt.test-signing-key must be configured with at least 32 bytes "
                    + "for local HS256 test-token verification";

    private final SecretKey signingKey;
    private final String issuer;
    private final ObjectMapper objectMapper;

    /** Fails fast before DataSource/Flyway initialization when the local test key is missing or too short. */
    @Bean
    public static BeanFactoryPostProcessor jwtSigningKeyValidator() {
        return beanFactory -> validateSigningKey(
                beanFactory.getBean(Environment.class)
                        .getProperty("leavedesk.security.jwt.test-signing-key", ""));
    }

    public SecurityConfig(
            @Value("${leavedesk.security.jwt.test-signing-key:}") String testSigningKey,
            @Value("${leavedesk.security.jwt.issuer:}") String issuer,
            ObjectMapper objectMapper) {
        this.signingKey = new SecretKeySpec(validateSigningKey(testSigningKey), HMAC_SHA256);
        this.issuer = issuer;
        this.objectMapper = objectMapper;
    }

    private static byte[] validateSigningKey(String testSigningKey) {
        byte[] keyBytes = testSigningKey == null
                ? new byte[0]
                : testSigningKey.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_HS256_KEY_BYTES) {
            throw new IllegalStateException(KEY_ERROR_MESSAGE);
        }
        return keyBytes;
    }

    @Bean
    public JwtDecoder jwtDecoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(signingKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        if (issuer != null && !issuer.isBlank()) {
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        }
        return decoder;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        RestAuthenticationEntryPoint authenticationEntryPoint =
                new RestAuthenticationEntryPoint(objectMapper);
        RestAccessDeniedHandler accessDeniedHandler = new RestAccessDeniedHandler(objectMapper);

        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/leave-types")
                            .hasAnyRole("EMPLOYEE", "MANAGER", "HR")
                        .requestMatchers("/api/v1/hr/leave-types/**").hasRole("HR")
                        .requestMatchers(HttpMethod.GET, "/api/v1/holidays")
                            .hasAnyRole("EMPLOYEE", "MANAGER", "HR")
                        .requestMatchers("/api/v1/hr/holidays/**").hasRole("HR")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(new JwtRoleConverter())));
        return http.build();
    }
}
