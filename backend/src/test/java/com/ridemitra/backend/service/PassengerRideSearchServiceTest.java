package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.PassengerRideSearchResponse;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.UserRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PassengerRideSearchServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RideRepository rideRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    private PassengerRideSearchService passengerRideSearchService;
    private User passengerUser;
    private Ride eligibleRide;

    @BeforeEach
    void setUp() {
        DriverIdentityResolver driverResolver = new DriverIdentityResolver(userRepository, null);
        DriverVerificationService verificationService = new DriverVerificationService(driverResolver, vehicleRepository);
        passengerRideSearchService = new PassengerRideSearchService(userRepository, rideRepository, verificationService);

        passengerUser = new User(
                "Sneha Patel",
                "passenger@ridemitra.com",
                "+919870000001",
                "hash",
                UserRole.PASSENGER,
                UserStatus.ACTIVE
        );
        ReflectionTestUtils.setField(passengerUser, "id", 1L);

        User driverUser = new User("Suresh", "suresh@ridemitra.com", "+919870000002", "hash", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(driverUser, "id", 2L);

        DriverProfile driverProfile = new DriverProfile(driverUser, "DL0120200001234", LocalDate.now().plusYears(2));
        driverProfile.approve("Verified", Instant.now());
        ReflectionTestUtils.setField(driverProfile, "id", 20L);

        Vehicle vehicle = new Vehicle(
                driverProfile,
                "DL01AB9999",
                "Maruti Suzuki",
                "Ertiga",
                2023,
                VehicleCategory.SUV,
                6,
                4,
                "RC998877",
                "INS-9988",
                LocalDate.now().plusMonths(8),
                LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(vehicle, "id", 200L);

        eligibleRide = new Ride(
                driverProfile,
                vehicle,
                "DEL",
                "IGI Airport",
                "Terminal 3",
                "Pillar 14B",
                "DLF Cyber City",
                "Gurugram",
                Instant.now().plus(2, ChronoUnit.HOURS),
                4,
                3,
                new BigDecimal("540.00"),
                null
        );
        ReflectionTestUtils.setField(eligibleRide, "id", 900L);
    }

    @Test
    void searchesEligibleRidesWithNormalizedFilters() {
        when(userRepository.findByEmail("passenger@ridemitra.com")).thenReturn(Optional.of(passengerUser));
        when(rideRepository.searchEligibleRides(
                eq(RideStatus.SCHEDULED),
                eq(2),
                any(Instant.class),
                any(),
                eq(UserStatus.ACTIVE),
                eq(DriverVerificationStatus.APPROVED),
                any(LocalDate.class),
                eq(true),
                eq("DEL"),
                eq(true),
                eq("%cyber%"),
                eq(VehicleCategory.SUV),
                eq(new BigDecimal("600.00")),
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(List.of(eligibleRide)));

        PagedResponse<PassengerRideSearchResponse> results = passengerRideSearchService.searchAvailableRides(
                "passenger@ridemitra.com",
                "del",
                " Cyber ",
                Instant.now(),
                Instant.now().plus(6, ChronoUnit.HOURS),
                VehicleCategory.SUV,
                2,
                new BigDecimal("600.00"),
                0,
                20
        );

        assertEquals(1, results.totalElements());
        assertEquals(900L, results.content().getFirst().rideId());
        assertEquals("Suresh", results.content().getFirst().driverName());
        assertEquals(VehicleCategory.SUV, results.content().getFirst().vehicleCategory());
        verify(rideRepository).searchEligibleRides(
                eq(RideStatus.SCHEDULED),
                eq(2),
                any(Instant.class),
                any(),
                eq(UserStatus.ACTIVE),
                eq(DriverVerificationStatus.APPROVED),
                any(LocalDate.class),
                eq(true),
                eq("DEL"),
                eq(true),
                eq("%cyber%"),
                eq(VehicleCategory.SUV),
                eq(new BigDecimal("600.00")),
                any(Pageable.class)
        );
    }

    @Test
    void validatesSearchParametersAndBlocksNonPassengerAccounts() {
        when(userRepository.findByEmail("passenger@ridemitra.com")).thenReturn(Optional.of(passengerUser));

        assertThrows(
                InvalidRequestException.class,
                () -> passengerRideSearchService.searchAvailableRides(
                        "passenger@ridemitra.com", "DEL", null, null, null, null, 0, null, 0, 20
                )
        );

        Instant now = Instant.now();
        assertThrows(
                InvalidRequestException.class,
                () -> passengerRideSearchService.searchAvailableRides(
                        "passenger@ridemitra.com", "DEL", null, now.plus(3, ChronoUnit.HOURS), now.plus(1, ChronoUnit.HOURS), null, 1, null, 0, 20
                )
        );

        passengerUser.setStatus(UserStatus.BLOCKED);
        assertThrows(
                AccessDeniedException.class,
                () -> passengerRideSearchService.searchAvailableRides(
                        "passenger@ridemitra.com", "DEL", null, null, null, null, 1, null, 0, 20
                )
        );
    }

    @Test
    void hidesCancelledOrIneligibleRidesOnSingleRideLookup() {
        when(userRepository.findByEmail("passenger@ridemitra.com")).thenReturn(Optional.of(passengerUser));
        when(rideRepository.findByIdWithDetails(900L)).thenReturn(Optional.of(eligibleRide));

        PassengerRideSearchResponse found = passengerRideSearchService.getEligibleRideDetails("passenger@ridemitra.com", 900L);
        assertEquals(900L, found.rideId());

        eligibleRide.cancelRide("Driver unavailable", Instant.now());
        assertThrows(
                ResourceNotFoundException.class,
                () -> passengerRideSearchService.getEligibleRideDetails("passenger@ridemitra.com", 900L)
        );
    }

    @Test
    void rejectsCompletedFullPastDepartureAndIneligibleDriverRides() {
        when(userRepository.findByEmail("passenger@ridemitra.com")).thenReturn(Optional.of(passengerUser));
        when(rideRepository.findByIdWithDetails(900L)).thenReturn(Optional.of(eligibleRide));

        // FULL ride must be rejected
        eligibleRide.reserveSeats(4);
        assertEquals(RideStatus.FULL, eligibleRide.getStatus());
        assertThrows(
                ResourceNotFoundException.class,
                () -> passengerRideSearchService.getEligibleRideDetails("passenger@ridemitra.com", 900L)
        );

        // COMPLETED ride must be rejected
        eligibleRide.startRide(Instant.now());
        eligibleRide.completeRide(Instant.now());
        assertEquals(RideStatus.COMPLETED, eligibleRide.getStatus());
        assertThrows(
                ResourceNotFoundException.class,
                () -> passengerRideSearchService.getEligibleRideDetails("passenger@ridemitra.com", 900L)
        );

        // Past departure time on an otherwise SCHEDULED ride must be rejected
        DriverProfile driverProfile = eligibleRide.getDriverProfile();
        Vehicle vehicle = eligibleRide.getVehicle();
        Ride pastRide = new Ride(
                driverProfile,
                vehicle,
                "DEL",
                "IGI Airport",
                "Terminal 3",
                "Pillar 14B",
                "DLF Cyber City",
                "Gurugram",
                Instant.now().minus(10, ChronoUnit.MINUTES),
                2,
                1,
                new BigDecimal("540.00"),
                null
        );
        ReflectionTestUtils.setField(pastRide, "id", 901L);
        when(rideRepository.findByIdWithDetails(901L)).thenReturn(Optional.of(pastRide));
        assertThrows(
                ResourceNotFoundException.class,
                () -> passengerRideSearchService.getEligibleRideDetails("passenger@ridemitra.com", 901L)
        );

        // Expired license or expired vehicle docs or unapproved driver must be rejected
        Ride futureRide = new Ride(
                driverProfile,
                vehicle,
                "DEL",
                "IGI Airport",
                "Terminal 3",
                "Pillar 14B",
                "DLF Cyber City",
                "Gurugram",
                Instant.now().plus(2, ChronoUnit.HOURS),
                2,
                1,
                new BigDecimal("540.00"),
                null
        );
        ReflectionTestUtils.setField(futureRide, "id", 902L);
        when(rideRepository.findByIdWithDetails(902L)).thenReturn(Optional.of(futureRide));

        driverProfile.setLicenseExpiryDate(LocalDate.now().minusDays(1));
        assertThrows(
                ResourceNotFoundException.class,
                () -> passengerRideSearchService.getEligibleRideDetails("passenger@ridemitra.com", 902L)
        );

        driverProfile.setLicenseExpiryDate(LocalDate.now().plusYears(2));
        vehicle.setInsuranceExpiryDate(LocalDate.now().minusDays(1));
        assertThrows(
                ResourceNotFoundException.class,
                () -> passengerRideSearchService.getEligibleRideDetails("passenger@ridemitra.com", 902L)
        );

        vehicle.setInsuranceExpiryDate(LocalDate.now().plusMonths(6));
        driverProfile.resetVerificationForReReview("Pending");
        assertThrows(
                ResourceNotFoundException.class,
                () -> passengerRideSearchService.getEligibleRideDetails("passenger@ridemitra.com", 902L)
        );
    }
}
