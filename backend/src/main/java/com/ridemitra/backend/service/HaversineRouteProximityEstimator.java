package com.ridemitra.backend.service;

import org.springframework.stereotype.Component;

/**
 * Straight-line geographical proximity calculator using the Haversine formula.
 * Computes great-circle straight-line distance in kilometers only; does NOT
 * represent actual road driving distance or route detour.
 */
@Component
public class HaversineRouteProximityEstimator implements RouteProximityEstimator {

    private static final double EARTH_RADIUS_KM = 6371.0;

    @Override
    public Double estimateDestinationDistanceKm(
            Double passengerLat,
            Double passengerLon,
            Double rideLat,
            Double rideLon
    ) {
        return calculateStraightLineKm(passengerLat, passengerLon, rideLat, rideLon);
    }

    @Override
    public Double estimatePickupDistanceKm(
            Double passengerPickupLat,
            Double passengerPickupLon,
            Double ridePickupLat,
            Double ridePickupLon
    ) {
        return calculateStraightLineKm(passengerPickupLat, passengerPickupLon, ridePickupLat, ridePickupLon);
    }

    public Double calculateStraightLineKm(Double lat1, Double lon1, Double lat2, Double lon2) {
        if (lat1 == null || lon1 == null || lat2 == null || lon2 == null) {
            return null;
        }

        double latDistanceRad = Math.toRadians(lat2 - lat1);
        double lonDistanceRad = Math.toRadians(lon2 - lon1);
        double lat1Rad = Math.toRadians(lat1);
        double lat2Rad = Math.toRadians(lat2);

        double a = Math.sin(latDistanceRad / 2.0) * Math.sin(latDistanceRad / 2.0)
                + Math.cos(lat1Rad) * Math.cos(lat2Rad)
                * Math.sin(lonDistanceRad / 2.0) * Math.sin(lonDistanceRad / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        double distanceKm = EARTH_RADIUS_KM * c;

        return Math.round(distanceKm * 100.0) / 100.0;
    }
}
