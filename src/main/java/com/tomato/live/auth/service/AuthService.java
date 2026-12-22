package com.tomato.live.auth.service;

import com.tomato.live.actor.entity.Restaurant;
import com.tomato.live.actor.entity.Rider;
import com.tomato.live.actor.entity.User;
import com.tomato.live.actor.enums.Role;
import com.tomato.live.actor.repository.RestaurantRepository;
import com.tomato.live.actor.repository.RiderRepository;
import com.tomato.live.actor.repository.UserRepository;
import com.tomato.live.auth.dto.AuthResponse;
import com.tomato.live.auth.dto.LoginRequest;
import com.tomato.live.auth.dto.RegisterRequest;
import com.tomato.live.auth.security.JwtService;
import com.tomato.live.common.exception.BusinessException;
import com.tomato.live.common.exception.ConflictException;
import com.tomato.live.common.exception.ForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final int DEFAULT_RIDER_CAPACITY = 2;

    private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

    private static final double MAX_GEO_LATITUDE = 85.05112878;

    private final UserRepository userRepository;

    private final RestaurantRepository restaurantRepository;

    private final RiderRepository riderRepository;

    private final PasswordEncoder passwordEncoder;

    private final JwtService jwtService;

    @Transactional
    public AuthResponse register(RegisterRequest request) {

        validateRegistration(request);

        String email = normalizeEmail(request.email());

        String phoneNumber = request.phoneNumber().trim();

        if (userRepository.existsByEmail(email)) {

            throw new ConflictException(
                    "EMAIL_ALREADY_EXISTS",
                    "Email is already registered"
            );
        }

        if (userRepository.existsByPhoneNumber(phoneNumber)) {

            throw new ConflictException(
                    "PHONE_NUMBER_ALREADY_EXISTS",
                    "Phone number is already registered"
            );
        }

        User user = User.builder()
                .name(request.name().trim())
                .email(email)
                .phoneNumber(phoneNumber)
                .passwordHash(
                        passwordEncoder.encode(request.password())
                )
                .role(request.role())
                .build();

        user = userRepository.saveAndFlush(user);

        UUID actorId = switch (user.getRole()) {

            case CUSTOMER -> user.getId();

            case RESTAURANT ->
                    createRestaurantProfile(user, request);

            case RIDER ->
                    createRiderProfile(user);

            case ADMIN ->
                    throw new ForbiddenException(
                            "Public admin registration is not allowed"
                    );
        };

        return buildAuthResponse(user, actorId);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {

        String email = normalizeEmail(request.email());

        if (exceedsPasswordByteLimit(request.password())) {

            throw new BadCredentialsException(
                    "Invalid email or password"
            );
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new BadCredentialsException(
                                "Invalid email or password"
                        )
                );

        if (!passwordEncoder.matches(
                request.password(),
                user.getPasswordHash())) {

            throw new BadCredentialsException(
                    "Invalid email or password"
            );
        }

        UUID actorId = resolveActorId(user);

        return buildAuthResponse(user, actorId);
    }

    private void validateRegistration(RegisterRequest request) {

        if (request.role() == null) {

            throw new BusinessException(
                    "ROLE_REQUIRED",
                    "Role is required"
            );
        }

        if (request.role() == Role.ADMIN) {

            throw new ForbiddenException(
                    "Public admin registration is not allowed"
            );
        }

        if (exceedsPasswordByteLimit(request.password())) {

            throw new BusinessException(
                    "PASSWORD_TOO_LONG",
                    "Password must not exceed 72 UTF-8 bytes"
            );
        }

        if (request.role() == Role.RESTAURANT) {

            validateRestaurantDetails(request);
        }
    }

    private void validateRestaurantDetails(
            RegisterRequest request) {

        if (request.restaurantName() == null
                || request.restaurantName().isBlank()) {

            throw new BusinessException(
                    "RESTAURANT_NAME_REQUIRED",
                    "Restaurant name is required"
            );
        }

        if (request.latitude() == null
                || request.longitude() == null) {

            throw new BusinessException(
                    "RESTAURANT_LOCATION_REQUIRED",
                    "Restaurant latitude and longitude are required"
            );
        }

        double latitude = request.latitude();

        double longitude = request.longitude();

        if (!Double.isFinite(latitude)
                || !Double.isFinite(longitude)
                || latitude < -MAX_GEO_LATITUDE
                || latitude > MAX_GEO_LATITUDE
                || longitude < -180.0
                || longitude > 180.0) {

            throw new BusinessException(
                    "INVALID_RESTAURANT_LOCATION",
                    "Restaurant coordinates are outside the supported range"
            );
        }
    }

    private UUID createRestaurantProfile(
            User user,
            RegisterRequest request) {

        Restaurant restaurant = Restaurant.builder()
                .user(user)
                .name(request.restaurantName().trim())
                .latitude(request.latitude())
                .longitude(request.longitude())
                .build();

        return restaurantRepository
                .saveAndFlush(restaurant)
                .getId();
    }

    private UUID createRiderProfile(User user) {

        Rider rider = Rider.builder()
                .user(user)
                .capacity(DEFAULT_RIDER_CAPACITY)
                .activeLoad(0)
                .build();

        return riderRepository
                .saveAndFlush(rider)
                .getId();
    }

    private UUID resolveActorId(User user) {

        return switch (user.getRole()) {

            case CUSTOMER, ADMIN -> user.getId();

            case RESTAURANT -> restaurantRepository
                    .findByUser_Id(user.getId())
                    .orElseThrow(() ->
                            new IllegalStateException(
                                    "Restaurant profile is missing"
                            )
                    )
                    .getId();

            case RIDER -> riderRepository
                    .findByUser_Id(user.getId())
                    .orElseThrow(() ->
                            new IllegalStateException(
                                    "Rider profile is missing"
                            )
                    )
                    .getId();
        };
    }

    private AuthResponse buildAuthResponse(
            User user,
            UUID actorId) {

        String token = jwtService.generateToken(
                user.getId(),
                actorId,
                user.getRole()
        );

        return new AuthResponse(
                token,
                "Bearer",
                jwtService.getExpirationSeconds(),
                user.getId(),
                actorId,
                user.getRole()
        );
    }

    private String normalizeEmail(String email) {

        return email.trim().toLowerCase(Locale.ROOT);
    }

    private boolean exceedsPasswordByteLimit(String password) {

        return password.getBytes(StandardCharsets.UTF_8).length
                > BCRYPT_MAX_PASSWORD_BYTES;
    }
}