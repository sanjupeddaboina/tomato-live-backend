package com.tomato.live.auth.security;

import com.tomato.live.actor.enums.Role;
import com.tomato.live.dispatch.scheduler.DispatchRecoveryScheduler;
import com.tomato.live.dispatch.scheduler.OutboxScheduler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.time.Duration;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.rabbitmq.listener.simple.auto-startup=false",
                "tomato.eval.enabled=false",
                "tomato.rate-limit.enabled=false"
        }
)
class HttpAuthorizationIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @MockitoBean
    private OutboxScheduler outboxScheduler;

    @MockitoBean
    private DispatchRecoveryScheduler recoveryScheduler;

    private final HttpClient httpClient =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

    private final List<UUID> userIds = new ArrayList<>();

    private UUID customerId;
    private UUID otherCustomerId;

    private UUID restaurantUserId;
    private UUID restaurantId;

    private UUID riderUserId;
    private UUID riderId;

    private UUID otherRiderUserId;
    private UUID otherRiderId;

    private UUID orderId;
    private UUID offerId;

    private String customerToken;
    private String otherCustomerToken;
    private String restaurantToken;
    private String riderToken;
    private String otherRiderToken;

    @DynamicPropertySource
    static void configureProperties(
            DynamicPropertyRegistry registry) {

        String jwtSecret = Base64.getEncoder()
                .encodeToString(new byte[32]);

        registry.add(
                "tomato.jwt.secret",
                () -> jwtSecret
        );

        registry.add(
                "tomato.payment.webhook-secret",
                () -> "local-payment-test-secret"
        );

        registry.add(
                "spring.data.redis.database",
                () -> 12
        );
    }

    @BeforeEach
    void setup() {

        customerId = createUser(Role.CUSTOMER);

        otherCustomerId = createUser(Role.CUSTOMER);

        restaurantUserId = createUser(Role.RESTAURANT);

        riderUserId = createUser(Role.RIDER);

        otherRiderUserId = createUser(Role.RIDER);

        restaurantId = UUID.randomUUID();

        jdbcTemplate.update("""
                INSERT INTO restaurants (
                    id,
                    user_id,
                    name,
                    latitude,
                    longitude,
                    created_at,
                    updated_at
                )
                VALUES (
                    ?, ?, ?, ?, ?,
                    clock_timestamp(),
                    clock_timestamp()
                )
                """,
                restaurantId,
                restaurantUserId,
                "Authorization Test Restaurant",
                17.4483,
                78.3915
        );

        riderId = createRider(riderUserId);

        otherRiderId = createRider(otherRiderUserId);

        orderId = UUID.randomUUID();

        jdbcTemplate.update("""
                INSERT INTO orders (
                    id,
                    customer_id,
                    restaurant_id,
                    status,
                    total,
                    drop_lat,
                    drop_lng,
                    idempotency_key,
                    request_hash,
                    dispatch_round,
                    refund_required,
                    paid_at,
                    promised_at,
                    next_dispatch_at,
                    created_at,
                    updated_at,
                    version
                )
                VALUES (
                    ?, ?, ?, 'READY',
                    540.00, ?, ?, ?, ?,
                    0, false,
                    clock_timestamp(),
                    clock_timestamp() + INTERVAL '60 minutes',
                    NULL,
                    clock_timestamp(),
                    clock_timestamp(),
                    0
                )
                """,
                orderId,
                customerId,
                restaurantId,
                17.4533,
                78.3965,
                "authorization-" + orderId,
                "a".repeat(64)
        );

        offerId = UUID.randomUUID();

        jdbcTemplate.update("""
                INSERT INTO rider_offers (
                    id,
                    order_id,
                    rider_id,
                    status,
                    dispatch_round,
                    created_at,
                    expires_at
                )
                VALUES (
                    ?, ?, ?, 'PENDING', 0,
                    clock_timestamp(),
                    clock_timestamp() + INTERVAL '10 minutes'
                )
                """,
                offerId,
                orderId,
                riderId
        );

        jdbcTemplate.update("""
                UPDATE riders
                SET active_load = 1
                WHERE id = ?
                """,
                riderId
        );

        customerToken = jwtService.generateToken(
                customerId,
                customerId,
                Role.CUSTOMER
        );

        otherCustomerToken = jwtService.generateToken(
                otherCustomerId,
                otherCustomerId,
                Role.CUSTOMER
        );

        restaurantToken = jwtService.generateToken(
                restaurantUserId,
                restaurantId,
                Role.RESTAURANT
        );

        riderToken = jwtService.generateToken(
                riderUserId,
                riderId,
                Role.RIDER
        );

        otherRiderToken = jwtService.generateToken(
                otherRiderUserId,
                otherRiderId,
                Role.RIDER
        );
    }

    // T1: Missing authentication.

    @Test
    void protectedEndpointWithoutTokenShouldReturn401()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/orders/" + orderId,
                null
        );

        assertStatus(401, response);
    }

    // T2: Invalid authentication.

    @Test
    void protectedEndpointWithInvalidTokenShouldReturn401()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/orders/" + orderId,
                "invalid-token"
        );

        assertStatus(401, response);
    }

    // T3: Customer can access their own order.

    @Test
    void customerShouldAccessOwnOrder()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/orders/" + orderId,
                customerToken
        );

        assertStatus(200, response);

        assertTrue(
                response.body().contains(orderId.toString())
        );
    }

    // T4: Customer cannot access another customer's order.

    @Test
    void customerShouldNotAccessAnotherCustomersOrder()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/orders/" + orderId,
                otherCustomerToken
        );

        assertStatus(403, response);
    }

    // T5: Customer cannot perform restaurant-only operations.

    @Test
    void customerShouldNotPerformRestaurantStatusUpdate()
            throws Exception {

        HttpResponse<String> response = post(
                "/api/orders/" + orderId + "/status",
                customerToken,
                """
                {
                    "status": "ACCEPTED"
                }
                """
        );

        assertStatus(403, response);

        assertEquals(
                "READY",
                getOrderStatus()
        );
    }

    // T6: Owning restaurant can access its order.

    @Test
    void restaurantShouldAccessOwnOrder()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/orders/" + orderId,
                restaurantToken
        );

        assertStatus(200, response);

        assertTrue(
                response.body().contains(orderId.toString())
        );
    }

    // T7: Customer cannot publish rider location.

    @Test
    void customerShouldNotPublishRiderLocation()
            throws Exception {

        HttpResponse<String> response = post(
                "/api/riders/" + riderId + "/location",
                customerToken,
                locationBody()
        );

        assertStatus(403, response);

        assertNoLocation(riderId);
    }

    // T8: Rider can publish their own location.

    @Test
    void riderShouldPublishOwnLocation()
            throws Exception {

        HttpResponse<String> response = post(
                "/api/riders/" + riderId + "/location",
                riderToken,
                locationBody()
        );

        assertStatus(204, response);

        assertNotNull(
                redisTemplate.opsForZSet().score(
                        "riders:lastseen",
                        riderId.toString()
                )
        );
    }

    // T9: Rider cannot publish another rider's location.

    @Test
    void riderShouldNotPublishAnotherRidersLocation()
            throws Exception {

        HttpResponse<String> response = post(
                "/api/riders/" + riderId + "/location",
                otherRiderToken,
                locationBody()
        );

        assertStatus(403, response);

        assertNoLocation(riderId);
    }

    // T10: Rider can view their own offers.

    @Test
    void riderShouldViewOwnOffers()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/riders/" + riderId + "/offers",
                riderToken
        );

        assertStatus(200, response);

        assertTrue(
                response.body().contains(offerId.toString())
        );

        assertTrue(
                response.body().contains(orderId.toString())
        );
    }

    // T11: Rider cannot view another rider's offers.

    @Test
    void riderShouldNotViewAnotherRidersOffers()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/riders/" + riderId + "/offers",
                otherRiderToken
        );

        assertStatus(403, response);
    }

    // T12: Rider cannot impersonate another rider
    // through the rider ID in the request path.

    @Test
    void riderShouldNotAcceptOfferUsingAnotherRidersId()
            throws Exception {

        HttpResponse<String> response = post(
                "/api/riders/" + riderId
                        + "/offers/" + offerId
                        + "/accept",
                otherRiderToken,
                null
        );

        assertStatus(403, response);

        assertOfferUnchanged();
    }

    // T13: Rider cannot accept another rider's offer
    // even when using their own rider ID.

    @Test
    void riderShouldNotAcceptOfferBelongingToAnotherRider()
            throws Exception {

        HttpResponse<String> response = post(
                "/api/riders/" + otherRiderId
                        + "/offers/" + offerId
                        + "/accept",
                otherRiderToken,
                null
        );

        assertStatus(403, response);

        assertOfferUnchanged();
    }

    // T14: Customer cannot access rider offers.

    @Test
    void customerShouldNotAccessRiderOffers()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/riders/" + riderId + "/offers",
                customerToken
        );

        assertStatus(403, response);
    }

    // T15: Public admin registration is prohibited.

    @Test
    void publicAdminRegistrationShouldBeRejected()
            throws Exception {

        String email =
                UUID.randomUUID() + "@authorization.test";

        String phoneNumber = generatePhoneNumber();

        try {

            String requestBody = """
                    {
                        "name": "Unauthorized Admin",
                        "email": "%s",
                        "phoneNumber": "%s",
                        "password": "TestPassword123",
                        "role": "ADMIN"
                    }
                    """.formatted(email, phoneNumber);

            HttpResponse<String> response = post(
                    "/api/auth/register",
                    null,
                    requestBody
            );

            assertStatus(403, response);

            assertEquals(
                    0,
                    count("""
                            SELECT COUNT(*)
                            FROM users
                            WHERE email = ?
                            """, email)
            );

        } finally {

            jdbcTemplate.update(
                    "DELETE FROM users WHERE email = ?",
                    email
            );
        }
    }

    // T16: Evaluation endpoints must remain protected
    // when evaluation mode is disabled.

    @Test
    void disabledEvaluationEndpointShouldRejectAccess()
            throws Exception {

        HttpResponse<String> response = post(
                "/api/eval/actors",
                customerToken,
                "{}"
        );

        assertStatus(403, response);
    }

    private UUID createUser(Role role) {

        UUID userId = UUID.randomUUID();

        userIds.add(userId);

        jdbcTemplate.update("""
                INSERT INTO users (
                    id,
                    name,
                    email,
                    phone_number,
                    password_hash,
                    role,
                    created_at,
                    updated_at
                )
                VALUES (
                    ?, ?, ?, ?, ?, ?,
                    clock_timestamp(),
                    clock_timestamp()
                )
                """,
                userId,
                "Authorization Test " + role.name(),
                userId + "@authorization.test",
                generatePhoneNumber(),
                "unused-test-password-hash",
                role.name()
        );

        return userId;
    }

    private UUID createRider(UUID userId) {

        UUID id = UUID.randomUUID();

        jdbcTemplate.update("""
                INSERT INTO riders (
                    id,
                    user_id,
                    capacity,
                    active_load,
                    created_at,
                    updated_at
                )
                VALUES (
                    ?, ?, 2, 0,
                    clock_timestamp(),
                    clock_timestamp()
                )
                """,
                id,
                userId
        );

        return id;
    }

    private String generatePhoneNumber() {

        String phoneNumber;

        do {

            phoneNumber = "9"
                    + ThreadLocalRandom.current()
                    .nextInt(100000000, 1000000000);

        } while (count("""
                SELECT COUNT(*)
                FROM users
                WHERE phone_number = ?
                """, phoneNumber) > 0);

        return phoneNumber;
    }

    private String getOrderStatus() {

        return jdbcTemplate.queryForObject("""
                SELECT status
                FROM orders
                WHERE id = ?
                """,
                String.class,
                orderId
        );
    }

    private void assertOfferUnchanged() {

        String status = jdbcTemplate.queryForObject("""
                SELECT status
                FROM rider_offers
                WHERE id = ?
                """,
                String.class,
                offerId
        );

        assertEquals("PENDING", status);

        assertEquals(
                0,
                count("""
                        SELECT COUNT(*)
                        FROM orders
                        WHERE id = ?
                          AND rider_id IS NOT NULL
                        """, orderId)
        );

        assertEquals(
                1,
                jdbcTemplate.queryForObject("""
                        SELECT active_load
                        FROM riders
                        WHERE id = ?
                        """,
                        Integer.class,
                        riderId
                )
        );

        assertEquals(
                0,
                jdbcTemplate.queryForObject("""
                        SELECT active_load
                        FROM riders
                        WHERE id = ?
                        """,
                        Integer.class,
                        otherRiderId
                )
        );
    }

    private void assertNoLocation(UUID id) {

        assertNull(
                redisTemplate.opsForZSet().score(
                        "riders:geo",
                        id.toString()
                )
        );

        assertNull(
                redisTemplate.opsForZSet().score(
                        "riders:lastseen",
                        id.toString()
                )
        );
    }

    private String locationBody() {

        return """
                {
                    "lat": 17.4483,
                    "lng": 78.3915
                }
                """;
    }

    private int count(String sql, Object... args) {

        Integer result = jdbcTemplate.queryForObject(
                sql,
                Integer.class,
                args
        );

        return result == null ? 0 : result;
    }

    private HttpResponse<String> get(
            String path,
            String token) throws Exception {

        return send("GET", path, token, null);
    }

    private HttpResponse<String> post(
            String path,
            String token,
            String body) throws Exception {

        return send("POST", path, token, body);
    }

    private HttpResponse<String> send(
            String method,
            String path,
            String token,
            String body) throws Exception {

        HttpRequest.Builder builder =
                HttpRequest.newBuilder()
                        .uri(
                                URI.create(
                                        "http://localhost:"
                                                + port + path
                                )
                        )
                        .timeout(Duration.ofSeconds(15))
                        .header(
                                "Accept",
                                "application/json"
                        );

        if (token != null) {

            builder.header(
                    "Authorization",
                    "Bearer " + token
            );
        }

        if (body != null) {

            builder.header(
                    "Content-Type",
                    "application/json"
            );
        }

        builder.method(
                method,
                body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body)
        );

        return httpClient.send(
                builder.build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private void assertStatus(
            int expected,
            HttpResponse<String> response) {

        assertEquals(
                expected,
                response.statusCode(),
                () -> "Unexpected HTTP response: "
                        + response.statusCode()
                        + ", body: "
                        + response.body()
        );
    }

    @AfterEach
    void cleanup() {

        removeRiderLocation(riderId);

        removeRiderLocation(otherRiderId);

        if (orderId != null) {

            jdbcTemplate.update(
                    "DELETE FROM outbox_events WHERE aggregate_id = ?",
                    orderId
            );

            jdbcTemplate.update(
                    "DELETE FROM order_events WHERE order_id = ?",
                    orderId
            );

            jdbcTemplate.update(
                    "DELETE FROM rider_offers WHERE order_id = ?",
                    orderId
            );

            jdbcTemplate.update(
                    "DELETE FROM order_items WHERE order_id = ?",
                    orderId
            );

            jdbcTemplate.update(
                    "DELETE FROM orders WHERE id = ?",
                    orderId
            );
        }

        if (riderId != null) {

            jdbcTemplate.update(
                    "DELETE FROM riders WHERE id = ?",
                    riderId
            );
        }

        if (otherRiderId != null) {

            jdbcTemplate.update(
                    "DELETE FROM riders WHERE id = ?",
                    otherRiderId
            );
        }

        if (restaurantId != null) {

            jdbcTemplate.update(
                    "DELETE FROM restaurants WHERE id = ?",
                    restaurantId
            );
        }

        for (UUID userId : userIds) {

            jdbcTemplate.update(
                    "DELETE FROM users WHERE id = ?",
                    userId
            );
        }
    }

    private void removeRiderLocation(UUID id) {

        if (id == null) {
            return;
        }

        redisTemplate.opsForZSet().remove(
                "riders:geo",
                id.toString()
        );

        redisTemplate.opsForZSet().remove(
                "riders:lastseen",
                id.toString()
        );
    }
}