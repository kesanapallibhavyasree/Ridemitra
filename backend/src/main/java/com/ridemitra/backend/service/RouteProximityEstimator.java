package com.ridemitra.backend.service;

/**
 * Abstraction for geographical proximity estimation between passenger and ride locations.
 * Allows future integration of road-routing APIs without modifying matching or scoring logic.
 */
public interface RouteProximityEstimator {

    /**
     * Estimates straight-line or routed proximity in kilometers between two destination coordinates.
     * Returns {@code null} if either coordinate pair is incomplete.
     */
    Double estimateDestinationDistanceKm(
            Double passengerLat,
            Double passengerLon,
            Double rideLat,
            Double rideLon
    );

    /**
     * Estimates straight-line or routed proximity in kilometers between two pickup coordinates.
     * Returns {@code null} if either coordinate pair is incomplete.
     */
    Double estimatePickupDistanceKm(
            Double passengerPickupLat,
            Double passengerPickupLon,
            Double ridePickupLat,
            Double ridePickupLon
    );
}
