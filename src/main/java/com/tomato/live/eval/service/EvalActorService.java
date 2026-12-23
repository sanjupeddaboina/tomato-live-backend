
package com.tomato.live.eval.service;

import com.tomato.live.actor.entity.Restaurant;
import com.tomato.live.actor.entity.Rider;
import com.tomato.live.actor.entity.User;
import com.tomato.live.actor.enums.Role;
import com.tomato.live.actor.repository.RestaurantRepository;
import com.tomato.live.actor.repository.RiderRepository;
import com.tomato.live.actor.repository.UserRepository;
import com.tomato.live.auth.security.JwtService;
import com.tomato.live.common.exception.BusinessException;
import com.tomato.live.eval.dto.EvalActorsRequest;
import com.tomato.live.eval.dto.EvalActorsResponse;
import com.tomato.live.location.service.LocationStore;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EvalActorService {

    private static final int MAX_TOTAL_ACTORS = 1000;

    private static final double MAX_GEO_LATITUDE = 85.05112878;

    private static final double LOCATION_OFFSET = 0.005;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderRepository riderRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LocationStore locationStore;

    private record InitialRiderLocation(
            UUID riderId,
            double latitude,
            double longitude
    ) {
    }

    @Transactional
    public EvalActorsResponse provisionActors(
            EvalActorsRequest request) {

        validateRequest(request);

        List<EvalActorsResponse.RiderActor> riders =
                new ArrayList<>();

        List<EvalActorsResponse.RestaurantActor> restaurants =
                new ArrayList<>();

        List<EvalActorsResponse.CustomerActor> customers =
                new ArrayList<>();

        List<InitialRiderLocation> initialRiderLocations =
                new ArrayList<>();

        Set<String> allocatedPhoneNumbers = new HashSet<>();

        // Generate an inaccessible random password for this batch.
        String passwordHash = passwordEncoder.encode(
                UUID.randomUUID().toString()
                        + UUID.randomUUID().toString()
        );

        // Create riders.
        for (int i = 0; i < request.riders(); i++) {

            User user = createUser(
                    Role.RIDER,
                    passwordHash,
                    allocatedPhoneNumbers
            );

            Rider rider = Rider.builder()
                    .user(user)
                    .capacity(request.riderCapacity())
                    .activeLoad(0)
                    .build();

            rider = riderRepository.save(rider);

            String token = jwtService.generateToken(
                    user.getId(),
                    rider.getId(),
                    Role.RIDER
            );

            riders.add(
                    new EvalActorsResponse.RiderActor(
                            rider.getId(),
                            token,
                            rider.getCapacity()
                    )
            );

            // Prepare the rider's initial Redis location.
            double latitude = generateLatitude(
                    request.near().lat()
            );

            double longitude = generateLongitude(
                    request.near().lng()
            );

            initialRiderLocations.add(
                    new InitialRiderLocation(
                            rider.getId(),
                            latitude,
                            longitude
                    )
            );
        }

        // Create restaurants.
        for (int i = 0; i < request.restaurants(); i++) {

            User user = createUser(
                    Role.RESTAURANT,
                    passwordHash,
                    allocatedPhoneNumbers
            );

            double latitude = generateLatitude(
                    request.near().lat()
            );

            double longitude = generateLongitude(
                    request.near().lng()
            );

            Restaurant restaurant = Restaurant.builder()
                    .user(user)
                    .name("Eval Restaurant " + user.getId())
                    .latitude(latitude)
                    .longitude(longitude)
                    .build();

            restaurant = restaurantRepository.save(restaurant);

            String token = jwtService.generateToken(
                    user.getId(),
                    restaurant.getId(),
                    Role.RESTAURANT
            );

            restaurants.add(
                    new EvalActorsResponse.RestaurantActor(
                            restaurant.getId(),
                            token
                    )
            );
        }

        // Create customers.
        for (int i = 0; i < request.customers(); i++) {

            User user = createUser(
                    Role.CUSTOMER,
                    passwordHash,
                    allocatedPhoneNumbers
            );

            String token = jwtService.generateToken(
                    user.getId(),
                    user.getId(),
                    Role.CUSTOMER
            );

            customers.add(
                    new EvalActorsResponse.CustomerActor(
                            user.getId(),
                            token
                    )
            );
        }

        // Flush pending database changes before returning.
        userRepository.flush();

        // Initialize Redis locations only after a successful
        // PostgreSQL transaction commit.
        initializeRiderLocationsAfterCommit(
                initialRiderLocations
        );

        return new EvalActorsResponse(
                List.copyOf(riders),
                List.copyOf(restaurants),
                List.copyOf(customers)
        );
    }

    private void initializeRiderLocationsAfterCommit(
            List<InitialRiderLocation> locations) {

        if (locations.isEmpty()) {
            return;
        }

        List<InitialRiderLocation> committedLocations =
                List.copyOf(locations);

        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCommit() {

                                for (InitialRiderLocation location
                                        : committedLocations) {

                                    locationStore.updateLocation(
                                            location.riderId(),
                                            location.latitude(),
                                            location.longitude()
                                    );
                                }
                            }
                        }
                );
    }

    private User createUser(
            Role role,
            String passwordHash,
            Set<String> allocatedPhoneNumbers) {

        String uniqueId = UUID.randomUUID().toString();

        String email = "eval-" + uniqueId + "@example.invalid";

        String phoneNumber = generateUniquePhoneNumber(
                allocatedPhoneNumbers
        );

        User user = User.builder()
                .name("Eval " + role.name() + " " + uniqueId)
                .email(email)
                .phoneNumber(phoneNumber)
                .passwordHash(passwordHash)
                .role(role)
                .build();

        return userRepository.save(user);
    }

    private String generateUniquePhoneNumber(
            Set<String> allocatedPhoneNumbers) {

        for (int attempt = 0; attempt < 100; attempt++) {

            long number = 6_000_000_000L
                    + RANDOM.nextLong(4_000_000_000L);

            String phoneNumber = Long.toString(number);

            if (allocatedPhoneNumbers.contains(phoneNumber)) {
                continue;
            }

            if (userRepository.existsByPhoneNumber(phoneNumber)) {
                continue;
            }

            allocatedPhoneNumbers.add(phoneNumber);
            return phoneNumber;
        }

        throw new BusinessException(
                "EVAL_PHONE_GENERATION_FAILED",
                "Unable to generate a unique evaluation phone number"
        );
    }

    private double generateLatitude(double centerLatitude) {

        double latitude = centerLatitude
                + RANDOM.nextDouble(
                -LOCATION_OFFSET,
                LOCATION_OFFSET
        );

        return Math.max(
                -MAX_GEO_LATITUDE,
                Math.min(MAX_GEO_LATITUDE, latitude)
        );
    }

    private double generateLongitude(double centerLongitude) {

        double longitude = centerLongitude
                + RANDOM.nextDouble(
                -LOCATION_OFFSET,
                LOCATION_OFFSET
        );

        if (longitude > 180.0) {
            longitude -= 360.0;
        }

        if (longitude < -180.0) {
            longitude += 360.0;
        }

        return longitude;
    }

    private void validateRequest(EvalActorsRequest request) {

        long totalActors = (long) request.riders()
                + request.restaurants()
                + request.customers();

        if (totalActors > MAX_TOTAL_ACTORS) {

            throw new BusinessException(
                    "EVAL_ACTOR_LIMIT_EXCEEDED",
                    "A maximum of 1000 actors can be provisioned "
                            + "in a single request"
            );
        }

        double latitude = request.near().lat();
        double longitude = request.near().lng();

        if (!Double.isFinite(latitude)
                || !Double.isFinite(longitude)
                || latitude < -MAX_GEO_LATITUDE
                || latitude > MAX_GEO_LATITUDE
                || longitude < -180.0
                || longitude > 180.0) {

            throw new BusinessException(
                    "INVALID_EVAL_LOCATION",
                    "Evaluation coordinates are outside "
                            + "the supported range"
            );
        }
    }
}
