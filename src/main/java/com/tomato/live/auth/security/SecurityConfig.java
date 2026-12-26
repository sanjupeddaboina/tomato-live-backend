package com.tomato.live.auth.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.tomato.live.actor.enums.Role;
import com.tomato.live.eval.EvalProperties;
import com.tomato.live.payment.config.PaymentProperties;
import com.tomato.live.ratelimit.config.RateLimitProperties;
import com.tomato.live.ratelimit.filter.RateLimitFilter;
import com.tomato.live.ratelimit.service.RateLimitService;

import lombok.RequiredArgsConstructor;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

import tools.jackson.databind.ObjectMapper;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import java.util.Base64;
import java.util.Collections;
import java.util.UUID;

@Configuration
@RequiredArgsConstructor
@EnableMethodSecurity
@EnableConfigurationProperties({
        JwtProperties.class,
        EvalProperties.class,
        PaymentProperties.class,
        RateLimitProperties.class
})
public class SecurityConfig {

    private final JwtProperties jwtProperties;

    private final JwtAuthenticationEntryPoint authenticationEntryPoint;

    private final JwtAccessDeniedHandler accessDeniedHandler;

    private final JwtRoleConverter jwtRoleConverter;

    private final EvalProperties evalProperties;

    @Bean
    public PasswordEncoder passwordEncoder() {

        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecretKey jwtSecretKey() {

        String secret = jwtProperties.secret();

        if (secret == null
                || secret.isBlank()
                || secret.equals("${JWT_SECRET}")) {

            throw new IllegalStateException(
                    "JWT_SECRET environment variable must be configured"
            );
        }

        byte[] keyBytes;

        try {

            keyBytes = Base64.getDecoder().decode(secret);

        } catch (IllegalArgumentException ex) {

            throw new IllegalStateException(
                    "JWT_SECRET must be valid Base64",
                    ex
            );
        }

        if (keyBytes.length < 32) {

            throw new IllegalStateException(
                    "JWT_SECRET must contain at least 32 bytes"
            );
        }

        return new SecretKeySpec(
                keyBytes,
                "HmacSHA256"
        );
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey secretKey) {

        return new NimbusJwtEncoder(
                new ImmutableSecret<>(secretKey)
        );
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey secretKey) {

        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        /*
         * Validate the presence of mandatory timestamp claims
         * before Spring Security performs default claim conversion.
         *
         * This prevents missing timestamps from being synthesized
         * before mandatory claim validation.
         */
        MappedJwtClaimSetConverter defaultClaimConverter =
                MappedJwtClaimSetConverter.withDefaults(
                        Collections.emptyMap()
                );

        decoder.setClaimSetConverter(claims -> {

            if (claims.get("iat") == null) {

                throw new BadJwtException(
                        "JWT issued-at timestamp is missing"
                );
            }

            if (claims.get("exp") == null) {

                throw new BadJwtException(
                        "JWT expiration is missing"
                );
            }

            return defaultClaimConverter.convert(claims);
        });

        OAuth2TokenValidator<Jwt> defaultValidator =
                JwtValidators.createDefaultWithIssuer(
                        jwtProperties.issuer()
                );

        OAuth2TokenValidator<Jwt> combinedValidator =
                new DelegatingOAuth2TokenValidator<>(
                        defaultValidator,
                        this::validateMandatoryClaims
                );

        decoder.setJwtValidator(combinedValidator);

        return decoder;
    }

    private OAuth2TokenValidatorResult validateMandatoryClaims(
            Jwt jwt) {

        Object subjectClaim = jwt.getClaims().get("sub");

        Object actorIdClaim = jwt.getClaims().get("actor_id");

        Object roleClaim = jwt.getClaims().get("role");

        if (!(subjectClaim instanceof String userId)
                || !isValidUuid(userId)) {

            return invalidToken(
                    "JWT subject is missing or invalid"
            );
        }

        if (!(actorIdClaim instanceof String actorId)
                || !isValidUuid(actorId)) {

            return invalidToken(
                    "JWT actor_id is missing or invalid"
            );
        }

        if (!(roleClaim instanceof String role)
                || role.isBlank()) {

            return invalidToken(
                    "JWT role is missing or invalid"
            );
        }

        Role validRole;

        try {

            validRole = Role.valueOf(role);

        } catch (IllegalArgumentException ex) {

            return invalidToken(
                    "JWT contains an unsupported role"
            );
        }

        if ((validRole == Role.CUSTOMER
                || validRole == Role.ADMIN)
                && !UUID.fromString(userId)
                .equals(UUID.fromString(actorId))) {

            return invalidToken(
                    "JWT actor identity is inconsistent"
            );
        }

        if (jwt.getExpiresAt() == null) {

            return invalidToken(
                    "JWT expiration is missing"
            );
        }

        if (jwt.getIssuedAt() == null) {

            return invalidToken(
                    "JWT issued-at timestamp is missing"
            );
        }

        if (!jwt.getExpiresAt().isAfter(jwt.getIssuedAt())) {

            return invalidToken(
                    "JWT expiration must be after its issued-at timestamp"
            );
        }

        return OAuth2TokenValidatorResult.success();
    }

    private boolean isValidUuid(String value) {

        if (value == null || value.isBlank()) {

            return false;
        }

        try {

            UUID uuid = UUID.fromString(value);

            return uuid.toString().equalsIgnoreCase(value);

        } catch (IllegalArgumentException ex) {

            return false;
        }
    }

    private OAuth2TokenValidatorResult invalidToken(
            String message) {

        OAuth2Error error = new OAuth2Error(
                "invalid_token",
                message,
                null
        );

        return OAuth2TokenValidatorResult.failure(error);
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(
                jwtRoleConverter
        );

        return converter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            RateLimitProperties rateLimitProperties,
            RateLimitService rateLimitService,
            ObjectMapper objectMapper) throws Exception {

        http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)

                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .authorizeHttpRequests(auth -> {

                    // Public OpenAPI documentation and Swagger UI.
                    auth.requestMatchers(
                            HttpMethod.GET,
                            "/docs",
                            "/swagger-ui.html",
                            "/swagger-ui/**",
                            "/v3/api-docs",
                            "/v3/api-docs/**",
                            "/v3/api-docs.yaml"
                    ).permitAll();

                    auth.requestMatchers(
                            HttpMethod.POST,
                            "/api/auth/register",
                            "/api/auth/login"
                    ).permitAll();

                    // Payment webhook uses HMAC authentication.
                    auth.requestMatchers(
                            HttpMethod.POST,
                            "/api/payments/webhook"
                    ).permitAll();

                    auth.requestMatchers(
                            HttpMethod.GET,
                            "/actuator/health",
                            "/actuator/health/**"
                    ).permitAll();

                    if (evalProperties.enabled()) {

                        auth.requestMatchers(
                                HttpMethod.POST,
                                "/api/eval/actors"
                        ).permitAll();
                    }

                    auth.requestMatchers(
                            "/api/eval/**"
                    ).denyAll();

                    auth.anyRequest().authenticated();
                })

                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(
                                authenticationEntryPoint
                        )
                        .accessDeniedHandler(
                                accessDeniedHandler
                        )
                )

                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(
                                authenticationEntryPoint
                        )
                        .accessDeniedHandler(
                                accessDeniedHandler
                        )
                        .jwt(jwt -> jwt
                                .jwtAuthenticationConverter(
                                        jwtAuthenticationConverter()
                                )
                        )
                );

        // Apply rate limiting after JWT authentication
        // and HTTP-level authorization.
        http.addFilterAfter(
                new RateLimitFilter(
                        rateLimitProperties,
                        rateLimitService,
                        objectMapper
                ),
                AuthorizationFilter.class
        );

        return http.build();
    }
}