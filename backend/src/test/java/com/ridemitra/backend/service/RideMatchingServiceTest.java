package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.MatchQuality;
import com.ridemitra.backend.dto.RideMatchRequest;
import com.ridemitra.backend.dto.RideMatchResponse;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.UserRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RideMatchingServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private RideRepository rideRepository;

    private RideMatchingService rideMatchingService;
    private User passengerUser;
    private DriverProfile driverProfile;
    private Vehicle sedanVehicle;
    private Instant preferredTime;

    @BeforeEach
    void setUp() {
        DriverIdentityResolver driverResolver = new DriverIdentityResolver(userRepository, driverProfileRepository);
        DriverVerificationService verificationService = new DriverVerificationService(driverResolver, vehicleRepository);
        rideMatchingService = new RideMatchingService(
                userRepository,
                rideRepository,
                new HaversineRouteProximityEstimator(),
                new RideMatchingScorer(),
                verificationService
        );

        passengerUser = new User("Sneha", "passenger@ridemitra.com", "+919870000001", "hash", UserRole.PASSENGER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(passengerUser, "id", 1L);

        User driverUser = new User("Suresh", "suresh@ridemitra.com", "+919870000002", "hash", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(driverUser, "id", 2L);

        driverProfile = new DriverProfile(driverUser, "DL0120200001234", LocalDate.now().plusYears(3));
        driverProfile.approve("Verified", Instant.now());
        driverProfile.setAverageRating(new BigDecimal("4.90"));
        ReflectionTestUtils.setField(driverProfile, "id", 20L);

        sedanVehicle = new Vehicle(
                driverProfile, "DL01AB1234", "Maruti", "Dzire", 2023, VehicleCategory.SEDAN,
                4, // N-1 = 3
                3, "RC112233", "INS-2026", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(sedanVehicle, "id", 200L);

        preferredTime = Instant.now().plus(2, ChronoUnit.HOURS);
    }

    @Test
    void ranksExactAndNearbyDestinationsWhileExcludingUnrelatedAndOverDetour() {
        Ride exactRide = buildRide(101L, "DLF Cyber City", "Gurugram", 28.4950, 77.0895, preferredTime, 3, 2, new BigDecimal("520.00"));
        Ride nearbyRide = buildRide(102L, "IFFCO Chowk", "Gurugram", 28.4775, 77.0725, preferredTime.plus(10, ChronoUnit.MINUTES), 3, 2, new BigDecimal("500.00"));
        Ride tooFarRide = buildRide(103L, "Noida Sector 62", "Noida", 28.6279, 77.3649, preferredTime, 3, 2, new BigDecimal("600.00"));

        when(userRepository.findByEmail("passenger@ridemitra.com")).thenReturn(Optional.of(passengerUser));
        when(rideRepository.findMatchCandidates(
                eq(RideStatus.SCHEDULED), eq("DEL"), eq(1), eq(1),
                any(Instant.class), any(Instant.class),
                eq(UserStatus.ACTIVE), eq(DriverVerificationStatus.APPROVED), any(LocalDate.class)
        )).thenReturn(List.of(nearbyRide, tooFarRide, exactRide));

        RideMatchRequest request = baseRequest(28.4950, 77.0895, RideOptionType.SHARED_POOL, 1, 1);
        RideMatchResponse response = rideMatchingService.findMatches("passenger@ridemitra.com", request);

        assertEquals(2, response.exactMatchCount());
        assertEquals(0, response.alternativeCount());
        assertEquals(101L, response.matches().get(0).ride().rideId());
        assertEquals(102L, response.matches().get(1).ride().rideId());
        verify(rideRepository, never()).save(any());
    }

    @Test
    void enforcesSoloVsSharedReservationRulesAndCapacityDistinction() {
        Ride partiallyReservedRide = buildRide(201L, "DLF Cyber City", "Gurugram", 28.4950, 77.0895, preferredTime, 3, 2, new BigDecimal("540.00"));
        partiallyReservedRide.reserveSeats(1); // 2 available, 1 reserved

        Ride unsharedRide = buildRide(202L, "DLF Cyber City", "Gurugram", preferredTimeTimePlus(5), 28.4950, 77.0895, 3, 2, new BigDecimal("560.00"));

        when(userRepository.findByEmail("passenger@ridemitra.com")).thenReturn(Optional.of(passengerUser));
        when(rideRepository.findMatchCandidates(any(), any(), anyInt(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(partiallyReservedRide, unsharedRide));

        // SOLO_RIDE excludes partiallyReservedRide (reservedSeats > 0)
        RideMatchResponse soloResult = rideMatchingService.findMatches(
                "passenger@ridemitra.com",
                baseRequest(28.4950, 77.0895, RideOptionType.SOLO_RIDE, 2, 1)
        );
        assertEquals(1, soloResult.exactMatchCount());
        assertEquals(202L, soloResult.matches().getFirst().ride().rideId());

        // SHARED_POOL includes partiallyReservedRide with 2 remaining seats
        RideMatchResponse sharedResult = rideMatchingService.findMatches(
                "passenger@ridemitra.com",
                baseRequest(28.4950, 77.0895, RideOptionType.SHARED_POOL, 2, 1)
        );
        assertEquals(2, sharedResult.exactMatchCount());
    }

    @Test
    void returnsAlternativesSeparatelyWithoutRelaxingSafetyOrCapacityRules() {
        // Ride departs 45 min after preferred (outside 30m primary window, inside 60m alternative window)
        Ride laterRide = buildRide(301L, "DLF Cyber City", "Gurugram", 28.4950, 77.0895, preferredTime.plus(45, ChronoUnit.MINUTES), 3, 2, new BigDecimal("520.00"));
        // Ride with expired vehicle insurance must STILL be excluded from alternatives
        DriverProfile badDriverProfile = new DriverProfile(driverProfile.getUser(), "DL0120200009999", LocalDate.now().plusYears(3));
        badDriverProfile.approve("Verified", Instant.now());
        ReflectionTestUtils.setField(badDriverProfile, "id", 21L);
        Vehicle expiredVehicle = new Vehicle(
                badDriverProfile, "DL01AB9999", "Hyundai", "Aura", 2023, VehicleCategory.SEDAN,
                4, 3, "RC99", "INS-99", LocalDate.now().minusDays(1), LocalDate.now().plusMonths(3)
        );
        ReflectionTestUtils.setField(expiredVehicle, "id", 201L);
        Ride expiredDocRide = new Ride(
                badDriverProfile, expiredVehicle, "DEL", "IGI Airport", "Terminal 3", "Pillar 14B",
                "DLF Cyber City", "Gurugram", preferredTime.plus(40, ChronoUnit.MINUTES), 3, 2, new BigDecimal("490.00"), null
        );
        ReflectionTestUtils.setField(expiredDocRide, "id", 302L);

        when(userRepository.findByEmail("passenger@ridemitra.com")).thenReturn(Optional.of(passengerUser));
        when(rideRepository.findMatchCandidates(any(), any(), anyInt(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(laterRide, expiredDocRide));

        RideMatchResponse response = rideMatchingService.findMatches(
                "passenger@ridemitra.com",
                baseRequest(28.4950, 77.0895, RideOptionType.SHARED_POOL, 1, 1)
        );

        assertEquals(0, response.exactMatchCount());
        assertEquals(1, response.alternativeCount());
        assertEquals(301L, response.alternatives().getFirst().ride().rideId());
        assertEquals(MatchQuality.ALTERNATIVE, response.alternatives().getFirst().matchQuality());
    }

    @Test
    void handlesMissingCoordinatesValidatesCoordinatePairsAndEnforcesPassengerRole() {
        Ride noCoordRide = buildRide(401L, "DLF Cyber City", "Gurugram", null, null, preferredTime, 3, 2, new BigDecimal("520.00"));
        Ride unrelatedNoCoordRide = buildRide(402L, "Dwarka Sector 21", "Dwarka", null, null, preferredTime, 3, 2, new BigDecimal("350.00"));

        when(userRepository.findByEmail("passenger@ridemitra.com")).thenReturn(Optional.of(passengerUser));
        when(rideRepository.findMatchCandidates(any(), any(), anyInt(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(noCoordRide, unrelatedNoCoordRide));

        RideMatchResponse textFallbackResponse = rideMatchingService.findMatches(
                "passenger@ridemitra.com",
                baseRequest(null, null, RideOptionType.SHARED_POOL, 1, 1)
        );
        assertEquals(1, textFallbackResponse.exactMatchCount());
        assertNull(textFallbackResponse.matches().getFirst().destinationDistanceKm());

        // Incomplete pickup coordinate pair must fail with 400
        RideMatchRequest invalidPickupPair = new RideMatchRequest(
                "DEL", "Terminal 3", null, 28.55, null,
                "DLF Cyber City", "Gurugram", null, null,
                preferredTime, 15, 30, 10.0, 1, 1,
                RideOptionType.SHARED_POOL, null, false, null, true, 10
        );
        assertThrows(InvalidRequestException.class, () -> rideMatchingService.findMatches("passenger@ridemitra.com", invalidPickupPair));

        // Non-passenger role rejected
        passengerUser.setStatus(UserStatus.BLOCKED);
        assertThrows(
                AccessDeniedException.class,
                () -> rideMatchingService.findMatches("passenger@ridemitra.com", baseRequest(null, null, RideOptionType.SHARED_POOL, 1, 1))
        );
    }

    private RideMatchRequest baseRequest(Double destLat, Double destLon, RideOptionType option, int seats, int bags) {
        return new RideMatchRequest(
                "DEL", "Terminal 3", "T3 Pillar 14B", 28.5562, 77.1000,
                "DLF Cyber City", "Gurugram", destLat, destLon,
                preferredTime, 15, 30, 10.0, seats, bags,
                option, VehicleCategory.SEDAN, false, null, true, 10
        );
    }

    private Instant preferredTimeTimePlus(int minutes) {
        return preferredTime.plus(minutes, ChronoUnit.MINUTES);
    }

    private Ride buildRide(
            Long id, String dest, String locality, Double lat, Double lon,
            Instant depTime, int seats, int bags, BigDecimal fare
    ) {
        Ride ride = new Ride(
                driverProfile, sedanVehicle, "DEL", "IGI Airport", "Terminal 3", "T3 Pillar 14B",
                dest, locality, depTime, seats, bags, fare, null
        );
        ride.setDestinationLatitude(lat);
        ride.setDestinationLongitude(lon);
        ReflectionTestUtils.setField(ride, "id", id);
        return ride;
    }

    private Ride buildRide(
            Long id, String dest, String locality, Instant depTime, Double lat, Double lon,
            int seats, int bags, BigDecimal fare
    ) {
        return buildRide(id, dest, locality, lat, lon, depTime, seats, bags, fare);
    }
}
