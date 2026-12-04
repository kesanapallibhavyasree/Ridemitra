package com.ridemitra.backend.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HaversineRouteProximityEstimatorTest {

    private final HaversineRouteProximityEstimator estimator = new HaversineRouteProximityEstimator();

    @Test
    void computesStraightLineHaversineDistanceAccurately() {
        // IGI Airport Terminal 3 (DEL) to DLF Cyber City Gurugram
        Double distanceKm = estimator.estimateDestinationDistanceKm(28.5562, 77.1000, 28.4950, 77.0895);

        assertNotNull(distanceKm);
        assertTrue(distanceKm > 6.5 && distanceKm < 7.2, "Expected ~6.88 km straight-line distance, got " + distanceKm);

        assertEquals(0.0, estimator.estimatePickupDistanceKm(28.5562, 77.1000, 28.5562, 77.1000));
    }

    @Test
    void returnsNullSafelyWhenAnyCoordinateIsMissing() {
        assertNull(estimator.estimateDestinationDistanceKm(null, 77.10, 28.49, 77.08));
        assertNull(estimator.estimateDestinationDistanceKm(28.55, null, 28.49, 77.08));
        assertNull(estimator.estimateDestinationDistanceKm(28.55, 77.10, null, 77.08));
        assertNull(estimator.estimatePickupDistanceKm(28.55, 77.10, 28.49, null));
    }
}
