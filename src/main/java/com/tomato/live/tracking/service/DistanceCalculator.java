package com.tomato.live.tracking.service;

import org.springframework.stereotype.Component;

@Component
public class DistanceCalculator {

    private static final double EARTH_RADIUS_KM = 6371.0;

    public double calculateDistanceKm(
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
}