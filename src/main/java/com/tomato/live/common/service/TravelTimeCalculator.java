package com.tomato.live.common.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class TravelTimeCalculator {

    private static final double EARTH_RADIUS_KM = 6371.0;

    private final double roadDistanceMultiplier;

    private final double averageSpeedKmph;

    private final int preparationMinutes;

    private final int assignmentMinutes;

    public TravelTimeCalculator(
            @Value("${tomato.eta.road-distance-multiplier:1.3}")
            double roadDistanceMultiplier,

            @Value("${tomato.eta.average-speed-kmph:20.0}")
            double averageSpeedKmph,

            @Value("${tomato.eta.preparation-minutes:15}")
            int preparationMinutes,

            @Value("${tomato.eta.assignment-minutes:5}")
            int assignmentMinutes
    ) {

        if (!Double.isFinite(roadDistanceMultiplier)
                || roadDistanceMultiplier < 1.0
                || roadDistanceMultiplier > 5.0) {

            throw new IllegalArgumentException(
                    "Road distance multiplier must be between 1 and 5"
            );
        }

        if (!Double.isFinite(averageSpeedKmph)
                || averageSpeedKmph < 1.0
                || averageSpeedKmph > 200.0) {

            throw new IllegalArgumentException(
                    "Average rider speed must be between 1 and 200 km/h"
            );
        }

        if (preparationMinutes < 0
                || preparationMinutes > 1440
                || assignmentMinutes < 0
                || assignmentMinutes > 1440) {

            throw new IllegalArgumentException(
                    "ETA time configuration is outside the supported range"
            );
        }

        this.roadDistanceMultiplier = roadDistanceMultiplier;
        this.averageSpeedKmph = averageSpeedKmph;
        this.preparationMinutes = preparationMinutes;
        this.assignmentMinutes = assignmentMinutes;
    }

    public double calculateStraightLineDistanceKm(
            double startLat,
            double startLng,
            double endLat,
            double endLng
    ) {

        double latDifference =
                Math.toRadians(endLat - startLat);

        double lngDifference =
                Math.toRadians(endLng - startLng);

        double startLatitude =
                Math.toRadians(startLat);

        double endLatitude =
                Math.toRadians(endLat);

        double a =
                Math.pow(Math.sin(latDifference / 2), 2)
                        + Math.cos(startLatitude)
                        * Math.cos(endLatitude)
                        * Math.pow(Math.sin(lngDifference / 2), 2);

        a = Math.max(0.0, Math.min(1.0, a));

        double c = 2 * Math.atan2(
                Math.sqrt(a),
                Math.sqrt(1 - a)
        );

        return EARTH_RADIUS_KM * c;
    }

    public double calculateRoadDistanceKm(
            double startLat,
            double startLng,
            double endLat,
            double endLng
    ) {

        return calculateStraightLineDistanceKm(
                startLat,
                startLng,
                endLat,
                endLng
        ) * roadDistanceMultiplier;
    }

    public double calculateTravelSeconds(
            double roadDistanceKm
    ) {

        if (!Double.isFinite(roadDistanceKm)
                || roadDistanceKm < 0) {

            throw new IllegalArgumentException(
                    "Travel distance must be finite and non-negative"
            );
        }

        return (roadDistanceKm / averageSpeedKmph)
                * 3600.0;
    }

    public long getPreparationSeconds() {

        return preparationMinutes * 60L;
    }

    public long getAssignmentSeconds() {

        return assignmentMinutes * 60L;
    }

    public Instant calculatePromisedAt(
            Instant createdAt,
            double restaurantLat,
            double restaurantLng,
            double dropLat,
            double dropLng
    ) {

        double deliveryDistance =
                calculateRoadDistanceKm(
                        restaurantLat,
                        restaurantLng,
                        dropLat,
                        dropLng
                );

        double deliverySeconds =
                calculateTravelSeconds(deliveryDistance);

        long promisedSeconds = (long) Math.ceil(
                getPreparationSeconds()
                        + deliverySeconds
                        + getAssignmentSeconds()
        );

        return createdAt.plusSeconds(promisedSeconds);
    }
}