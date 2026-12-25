package com.tomato.live.auth.security;

import com.tomato.live.actor.enums.Role;
import com.tomato.live.eval.EvalProperties;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import javax.crypto.SecretKey;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class JwtSecurityTest {

    private static final String ISSUER = "tomato-live";
    private static final long EXPIRATION_SECONDS = 3600;

    private SecurityConfig securityConfig;
    private SecretKey secretKey;
    private JwtEncoder jwtEncoder;
    private JwtDecoder jwtDecoder;
    private JwtService jwtService;

    @BeforeEach
    void setUp() {

        JwtProperties properties = new JwtProperties(
                generateSecret(),
                ISSUER,
                EXPIRATION_SECONDS
        );

        securityConfig = createConfig(properties);

        secretKey = securityConfig.jwtSecretKey();

        jwtEncoder = securityConfig.jwtEncoder(secretKey);

        jwtDecoder = securityConfig.jwtDecoder(secretKey);

        jwtService = new JwtService(
                jwtEncoder,
                properties
        );
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void validTokenShouldBeAcceptedForEveryRole(Role role) {

        UUID userId = UUID.randomUUID();

        UUID actorId = switch (role) {
            case CUSTOMER, ADMIN -> userId;
            case RESTAURANT, RIDER -> UUID.randomUUID();
        };

        String token = jwtService.generateToken(
                userId,
                actorId,
                role
        );

        Jwt jwt = jwtDecoder.decode(token);

        assertEquals(
                userId.toString(),
                jwt.getSubject()
        );

        assertEquals(
                actorId.toString(),
                jwt.getClaimAsString("actor_id")
        );

        assertEquals(
                role.name(),
                jwt.getClaimAsString("role")
        );

        assertEquals(
                ISSUER,
                jwt.getClaimAsString("iss")
        );

        assertNotNull(jwt.getId());
        assertNotNull(jwt.getIssuedAt());
        assertNotNull(jwt.getExpiresAt());

        assertTrue(
                jwt.getExpiresAt().isAfter(
                        jwt.getIssuedAt()
                )
        );

        assertTrue(
                new JwtRoleConverter()
                        .convert(jwt)
                        .stream()
                        .anyMatch(authority ->
                                authority.getAuthority()
                                        .equals(
                                                "ROLE_" + role.name()
                                        )
                        )
        );
    }

    @Test
    void tamperedSignatureShouldBeRejected() {

        UUID userId = UUID.randomUUID();

        String token = jwtService.generateToken(
                userId,
                userId,
                Role.CUSTOMER
        );

        String[] parts = token.split("\\.");

        char original = parts[2].charAt(0);

        char replacement =
                original == 'A' ? 'B' : 'A';

        String tamperedToken =
                parts[0] + "." +
                        parts[1] + "." +
                        replacement +
                        parts[2].substring(1);

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(tamperedToken)
        );
    }

    @Test
    void tokenSignedWithDifferentSecretShouldBeRejected() {

        SecurityConfig otherConfig = createConfig(
                new JwtProperties(
                        generateSecret(),
                        ISSUER,
                        EXPIRATION_SECONDS
                )
        );

        JwtEncoder otherEncoder =
                otherConfig.jwtEncoder(
                        otherConfig.jwtSecretKey()
                );

        UUID userId = UUID.randomUUID();

        JwtClaimsSet claims = validClaims(userId)
                .build();

        String token = encode(
                otherEncoder,
                claims
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void expiredTokenShouldBeRejected() {

        Instant now = Instant.now();

        JwtClaimsSet claims =
                validClaims(UUID.randomUUID())
                        .issuedAt(now.minusSeconds(7200))
                        .expiresAt(now.minusSeconds(3600))
                        .build();

        assertRejected(claims);
    }

    @Test
    void incorrectIssuerShouldBeRejected() {

        JwtClaimsSet claims =
                validClaims(UUID.randomUUID())
                        .issuer("invalid-issuer")
                        .build();

        assertRejected(claims);
    }

    @Test
    void missingRoleShouldBeRejected() {

        JwtClaimsSet claims =
                validClaims(UUID.randomUUID())
                        .claims(map -> map.remove("role"))
                        .build();

        assertRejected(claims);
    }

    @Test
    void unsupportedRoleShouldBeRejected() {

        JwtClaimsSet claims =
                validClaims(UUID.randomUUID())
                        .claim("role", "SUPER_ADMIN")
                        .build();

        assertRejected(claims);
    }

    @Test
    void missingActorIdShouldBeRejected() {

        JwtClaimsSet claims =
                validClaims(UUID.randomUUID())
                        .claims(map -> map.remove("actor_id"))
                        .build();

        assertRejected(claims);
    }

    @Test
    void invalidActorIdShouldBeRejected() {

        JwtClaimsSet claims =
                validClaims(UUID.randomUUID())
                        .claim("actor_id", "invalid-uuid")
                        .build();

        assertRejected(claims);
    }

    @Test
    void invalidSubjectShouldBeRejected() {

        JwtClaimsSet claims =
                validClaims(UUID.randomUUID())
                        .subject("invalid-user-id")
                        .build();

        assertRejected(claims);
    }

    @Test
    void inconsistentCustomerIdentityShouldBeRejected() {

        JwtClaimsSet claims =
                validClaims(UUID.randomUUID())
                        .claim(
                                "actor_id",
                                UUID.randomUUID().toString()
                        )
                        .build();

        assertRejected(claims);
    }

    @Test
    void inconsistentAdminIdentityShouldBeRejected() {

        JwtClaimsSet claims =
                validClaims(UUID.randomUUID())
                        .claim("role", "ADMIN")
                        .claim(
                                "actor_id",
                                UUID.randomUUID().toString()
                        )
                        .build();

        assertRejected(claims);
    }

    @Test
    void missingExpirationShouldBeRejected() {

        JwtClaimsSet claims =
                validClaims(UUID.randomUUID())
                        .claims(map -> map.remove("exp"))
                        .build();

        assertRejected(claims);
    }

    @Test
    void missingIssuedAtShouldBeRejected()
            throws JOSEException {

        UUID userId = UUID.randomUUID();

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(userId.toString())
                .expirationTime(
                        Date.from(
                                Instant.now().plusSeconds(
                                        EXPIRATION_SECONDS
                                )
                        )
                )
                .jwtID(UUID.randomUUID().toString())
                .claim("actor_id", userId.toString())
                .claim("role", "CUSTOMER")
                .build();

        String token = signRawToken(claims);

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void expirationBeforeIssuedAtShouldBeRejected()
            throws JOSEException {

        UUID userId = UUID.randomUUID();

        Instant now = Instant.now();

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(userId.toString())
                .issueTime(
                        Date.from(now.plusSeconds(600))
                )
                .expirationTime(
                        Date.from(now.plusSeconds(300))
                )
                .jwtID(UUID.randomUUID().toString())
                .claim("actor_id", userId.toString())
                .claim("role", "CUSTOMER")
                .build();

        String token = signRawToken(claims);

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void malformedTokenShouldBeRejected() {

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode("invalid-token")
        );
    }

    @Test
    void shortSigningSecretShouldBeRejected() {

        String shortSecret = Base64.getEncoder()
                .encodeToString(new byte[16]);

        SecurityConfig config = createConfig(
                new JwtProperties(
                        shortSecret,
                        ISSUER,
                        EXPIRATION_SECONDS
                )
        );

        assertThrows(
                IllegalStateException.class,
                config::jwtSecretKey
        );
    }

    @Test
    void invalidBase64SecretShouldBeRejected() {

        SecurityConfig config = createConfig(
                new JwtProperties(
                        "invalid-base64-!!!",
                        ISSUER,
                        EXPIRATION_SECONDS
                )
        );

        assertThrows(
                IllegalStateException.class,
                config::jwtSecretKey
        );
    }

    private JwtClaimsSet.Builder validClaims(UUID userId) {

        Instant now = Instant.now();

        return JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(
                        now.plusSeconds(EXPIRATION_SECONDS)
                )
                .id(UUID.randomUUID().toString())
                .claim("actor_id", userId.toString())
                .claim("role", "CUSTOMER");
    }

    private void assertRejected(JwtClaimsSet claims) {

        String token = encode(jwtEncoder, claims);

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    private String encode(
            JwtEncoder encoder,
            JwtClaimsSet claims) {

        JwsHeader header = JwsHeader
                .with(MacAlgorithm.HS256)
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(
                        header,
                        claims
                )
        ).getTokenValue();
    }

    private String signRawToken(JWTClaimsSet claims)
            throws JOSEException {

        SignedJWT signedJWT = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .type(JOSEObjectType.JWT)
                        .build(),
                claims
        );

        signedJWT.sign(
                new MACSigner(secretKey.getEncoded())
        );

        return signedJWT.serialize();
    }

    private static SecurityConfig createConfig(
            JwtProperties properties) {

        return new SecurityConfig(
                properties,
                mock(JwtAuthenticationEntryPoint.class),
                mock(JwtAccessDeniedHandler.class),
                new JwtRoleConverter(),
                new EvalProperties(false)
        );
    }

    private static String generateSecret() {

        byte[] key = new byte[32];

        new SecureRandom().nextBytes(key);

        return Base64.getEncoder()
                .encodeToString(key);
    }
}