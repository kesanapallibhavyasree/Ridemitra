package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.MatchQuality;
import com.ridemitra.backend.dto.RideMatchItemResponse;
import com.ridemitra.backend.dto.RideMatchRequest;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RideMatchingScorerTest {

    private final RideMatchingScorer scorer = new RideMatchingScorer();

    private DriverProfile driverProfile;
    private Vehicle vehicle;
    private Instant preferredDeparture;

    @BeforeEach
    void setUp() {
        User driverUser = new User("Suresh", "suresh@ridemitra.com", "+919870000010", "hash", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(driverUser, "id", 1L);

        driverProfile = new DriverProfile(driverUser, "DL0120210001234", LocalDate.now().plusYears(3));
        driverProfile.approve("Verified", Instant.now());
        driverProfile.setAverageRating(new BigDecimal("4.80"));
        ReflectionTestUtils.setField(driverProfile, "id", 10L);

        vehicle = new Vehicle(
                driverProfile,
                "DL01AB1234",
                "Maruti Suzuki",
                "Dzire",
                2023,
                VehicleCategory.SEDAN,
                4,
                3,
                "RC112233",
                "INS-2026",
                LocalDate.now().plusMonths(6),
                LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(vehicle, "id", 100L);

        preferredDeparture = Instant.now().plus(2, ChronoUnit.HOURS);
    }

    @Test
    void scoresExactMatchWithinValidRangeAndGeneratesReasons() {
        Ride ride = createRide(500L, "DLF Cyber City", "Gurugram", preferredDeparture, new BigDecimal("500.00"));
        RideMatchRequest request = new RideMatchRequest(
                "DEL", "Terminal 3", "T3 Pillar 14B", null, null,
                "DLF Cyber City", "Gurugram", 28.4950, 77.0895,
                preferredDeparture, 15, 30, 10.0, 1, 1,
                RideOptionType.SHARED_POOL, VehicleCategory.SEDAN, false, null, true, 10
        );

        RideMatchItemResponse scored = scorer.scoreCandidate(
                ride, request, 0.2, null, 10.0, 15, 30,
                new BigDecimal("500.00"), new BigDecimal("600.00"), false, List.of()
        );

        assertTrue(scored.matchScore() >= 90.0 && scored.matchScore() <= 100.0);
        assertEquals(MatchQuality.EXACT, scored.matchQuality());
        assertFalse(scored.matchReasons().isEmpty());
        assertEquals(30.0, scored.scoreBreakdown().destinationScore());
        assertEquals(25.0, scored.scoreBreakdown().timeScore());
        assertEquals(10.0, scored.scoreBreakdown().pickupScore());
        assertEquals(10.0, scored.scoreBreakdown().seatScore());
        assertEquals(8.5, scored.scoreBreakdown().luggageScore()); // 7.0 base + 1.5 for 1 spare bag
    }

    @Test
    void handlesMissingCoordinatesAndNullDriverRatingSafely() {
        driverProfile.setAverageRating(null);
        Ride ride = createRide(501L, "Connaught Place", "Central Delhi", preferredDeparture.plus(10, ChronoUnit.MINUTES), new BigDecimal("550.00"));
        RideMatchRequest request = new RideMatchRequest(
                "DEL", "Terminal 3", null, null, null,
                "Connaught Place", "Central Delhi", null, null,
                preferredDeparture, 15, 30, 10.0, 1, 1,
                RideOptionType.SHARED_POOL, null, false, null, true, 10
        );

        RideMatchItemResponse scored = scorer.scoreCandidate(
                ride, request, null, null, 10.0, 15, 30,
                new BigDecimal("550.00"), new BigDecimal("550.00"), false, List.of()
        );

        assertNull(scored.destinationDistanceKm());
        assertTrue(scored.matchScore() > 0.0 && scored.matchScore() <= 100.0);
        assertEquals(3.5, scored.scoreBreakdown().driverRatingScore());
        assertEquals(3.5, scored.scoreBreakdown().preferenceAndRatingScore());
    }

    @Test
    void ranksHigherScoreFirstAndAppliesConsistentTieBreakers() {
        Ride closerRide = createRide(601L, "Cyber City", "Gurugram", preferredDeparture, new BigDecimal("520.00"));
        Ride cheaperTieRide = createRide(602L, "Cyber City", "Gurugram", preferredDeparture, new BigDecimal("480.00"));

        RideMatchRequest request = new RideMatchRequest(
                "DEL", "Terminal 3", "T3 Pillar 14B", null, null,
                "Cyber City", "Gurugram", 28.4950, 77.0895,
                preferredDeparture, 15, 30, 10.0, 1, 1,
                RideOptionType.SHARED_POOL, VehicleCategory.SEDAN, false, null, true, 10
        );

        RideMatchItemResponse higherScore = scorer.scoreCandidate(
                closerRide, request, 0.4, null, 10.0, 15, 30,
                new BigDecimal("480.00"), new BigDecimal("520.00"), false, List.of()
        );
        RideMatchItemResponse lowerScore = scorer.scoreCandidate(
                cheaperTieRide, request, 4.0, null, 10.0, 15, 30,
                new BigDecimal("480.00"), new BigDecimal("520.00"), false, List.of()
        );

        List<RideMatchItemResponse> sorted = List.of(lowerScore, higherScore).stream()
                .sorted(RideMatchingScorer.RANKING_COMPARATOR)
                .toList();

        assertEquals(601L, sorted.getFirst().ride().rideId());
    }

    @Test
    void normalizesDestinationAliasesAndRejectsUnrelatedLocalities() {
        Ride whitefieldRide = createRide(701L, "Whitefield, Bengaluru", "Karnataka", preferredDeparture, new BigDecimal("600.00"));
        RideMatchRequest whiteFieldReq = new RideMatchRequest(
                "BLR", "Terminal 2", null, null, null,
                "White Field", "Bengaluru", null, null,
                preferredDeparture, 20, 60, 15.0, 1, 1,
                RideOptionType.SHARED_POOL, null, false, null, false, 15
        );
        assertNotEquals(
                RideMatchingScorer.TextMatchLevel.UNRELATED,
                scorer.evaluateDestinationTextSimilarity(whitefieldRide, whiteFieldReq)
        );

        Ride cpRide = createRide(702L, "Connaught Place", "New Delhi", preferredDeparture, new BigDecimal("500.00"));
        RideMatchRequest cpReq = new RideMatchRequest(
                "DEL", "Terminal 3", null, null, null,
                "CP", "Central Delhi", null, null,
                preferredDeparture, 20, 60, 15.0, 1, 1,
                RideOptionType.SHARED_POOL, null, false, null, false, 15
        );
        assertEquals(
                RideMatchingScorer.TextMatchLevel.EXACT_DESTINATION,
                scorer.evaluateDestinationTextSimilarity(cpRide, cpReq)
        );

        Ride cyberCityRide = createRide(703L, "Cyber City", "Gurugram", preferredDeparture, new BigDecimal("500.00"));
        RideMatchRequest eCityReq = new RideMatchRequest(
                "BLR", "Terminal 1", null, null, null,
                "Electronic City", "Bengaluru", null, null,
                preferredDeparture, 20, 60, 15.0, 1, 1,
                RideOptionType.SHARED_POOL, null, false, null, false, 15
        );
        assertEquals(
                RideMatchingScorer.TextMatchLevel.UNRELATED,
                scorer.evaluateDestinationTextSimilarity(cyberCityRide, eCityReq)
        );
    }

    private Ride createRide(Long id, String dest, String locality, Instant depTime, BigDecimal fare) {
        Ride ride = new Ride(
                driverProfile, vehicle, "DEL", "IGI Airport", "Terminal 3", "T3 Pillar 14B",
                dest, locality, depTime, 3, 2, fare, null
        );
        ride.setDestinationLatitude(28.4950);
        ride.setDestinationLongitude(77.0895);
        ReflectionTestUtils.setField(ride, "id", id);
        return ride;
    }
}
