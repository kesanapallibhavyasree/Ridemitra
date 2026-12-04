package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.CancelRideRequest;
import com.ridemitra.backend.dto.CreateRideRequest;
import com.ridemitra.backend.dto.DriverRideResponse;
import com.ridemitra.backend.dto.UpdateRideRequest;
import com.ridemitra.backend.dto.UpdateRideSeatsRequest;
import com.ridemitra.backend.dto.UpdateRideStatusRequest;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DriverRideServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private RideRepository rideRepository;

    @Mock
    private CancellationAndRefundService cancellationAndRefundService;

    private DriverRideService driverRideService;
    private User activeDriver;
    private DriverProfile approvedProfile;
    private Vehicle validVehicle;

    @BeforeEach
    void setUp() {
        DriverIdentityResolver resolver = new DriverIdentityResolver(userRepository, driverProfileRepository);
        DriverVerificationService verificationService = new DriverVerificationService(resolver, vehicleRepository);
        driverRideService = new DriverRideService(
                resolver,
                verificationService,
                driverProfileRepository,
                vehicleRepository,
                rideRepository,
                cancellationAndRefundService
        );

        activeDriver = new User("Rajesh", "driver@ridemitra.com", "+919876543210", "hash", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(activeDriver, "id", 1L);

        approvedProfile = new DriverProfile(activeDriver, "DL0120210001234", LocalDate.now().plusYears(3));
        approvedProfile.approve("Verified", Instant.now());
        ReflectionTestUtils.setField(approvedProfile, "id", 10L);

        validVehicle = new Vehicle(
                approvedProfile,
                "DL01AB1234",
                "Toyota",
                "Innova",
                2023,
                VehicleCategory.SUV,
                6, // N-1 allowed = 5
                4,
                "RC112233",
                "INS-2026",
                LocalDate.now().plusMonths(8),
                LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(validVehicle, "id", 100L);
    }

    @Test
    void createsRideForEligibleDriverAndRejectsUnapprovedDriver() {
        when(userRepository.findByEmail("driver@ridemitra.com")).thenReturn(Optional.of(activeDriver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(approvedProfile));
        when(vehicleRepository.findByDriverProfileId(10L)).thenReturn(Optional.of(validVehicle));
        when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> {
            Ride r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "id", 500L);
            return r;
        });

        CreateRideRequest request = new CreateRideRequest(
                "del",
                "Indira Gandhi International Airport",
                "Terminal 3",
                "Pillar 14B",
                "DLF Cyber City",
                "Gurugram",
                28.4950,
                77.0895,
                new BigDecimal("14.50"),
                25,
                Instant.now().plus(2, ChronoUnit.HOURS),
                4,
                3,
                new BigDecimal("540.00"),
                "AC on"
        );

        DriverRideResponse response = driverRideService.createRide("driver@ridemitra.com", request);

        assertEquals(500L, response.rideId());
        assertEquals("DEL", response.sourceAirportCode());
        assertEquals(4, response.totalOfferedSeats());
        assertEquals(4, response.availableSeats());
        assertEquals(RideStatus.SCHEDULED, response.status());

        // Unapproved driver must be rejected
        approvedProfile.resetVerificationForReReview("Pending review");
        assertThrows(
                AccessDeniedException.class,
                () -> driverRideService.createRide("driver@ridemitra.com", request)
        );
    }

    @Test
    void rejectsPastDepartureTimeAndExceedingNMinusOneSeats() {
        when(userRepository.findByEmail("driver@ridemitra.com")).thenReturn(Optional.of(activeDriver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(approvedProfile));
        when(vehicleRepository.findByDriverProfileId(10L)).thenReturn(Optional.of(validVehicle));

        CreateRideRequest pastRequest = new CreateRideRequest(
                "DEL",
                null,
                "Terminal 3",
                null,
                "Connaught Place",
                "New Delhi",
                null,
                null,
                null,
                null,
                Instant.now().plus(5, ChronoUnit.MINUTES),
                3,
                2,
                new BigDecimal("400.00"),
                null
        );
        assertThrows(
                InvalidRequestException.class,
                () -> driverRideService.createRide("driver@ridemitra.com", pastRequest)
        );

        CreateRideRequest overCapacityRequest = new CreateRideRequest(
                "DEL",
                null,
                "Terminal 3",
                null,
                "Connaught Place",
                "New Delhi",
                null,
                null,
                null,
                null,
                Instant.now().plus(2, ChronoUnit.HOURS),
                6, // Exceeds N-1 (6 - 1 = 5)
                2,
                new BigDecimal("400.00"),
                null
        );
        assertThrows(
                InvalidRequestException.class,
                () -> driverRideService.createRide("driver@ridemitra.com", overCapacityRequest)
        );
    }

    @Test
    void enforcesStrictOwnershipAcrossReadUpdateSeatAndCancelOperations() {
        User otherDriver = new User("Other", "other@ridemitra.com", "+919800000002", "hash", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(otherDriver, "id", 2L);
        DriverProfile otherProfile = new DriverProfile(otherDriver, "DL0220210009999", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(otherProfile, "id", 20L);

        Ride ownedByPrimary = new Ride(
                approvedProfile,
                validVehicle,
                "DEL",
                "IGI Airport",
                "Terminal 3",
                "Pillar 8B",
                "Noida Sector 62",
                "Noida",
                Instant.now().plus(3, ChronoUnit.HOURS),
                4,
                3,
                new BigDecimal("650.00"),
                null
        );
        ReflectionTestUtils.setField(ownedByPrimary, "id", 700L);

        when(userRepository.findByEmail("other@ridemitra.com")).thenReturn(Optional.of(otherDriver));
        when(driverProfileRepository.findByUserId(2L)).thenReturn(Optional.of(otherProfile));
        when(rideRepository.findByIdWithDetails(700L)).thenReturn(Optional.of(ownedByPrimary));

        assertThrows(AccessDeniedException.class, () -> driverRideService.getMyRide("other@ridemitra.com", 700L));
        assertThrows(
                AccessDeniedException.class,
                () -> driverRideService.updateRideSeats("other@ridemitra.com", 700L, new UpdateRideSeatsRequest(2))
        );
        assertThrows(
                AccessDeniedException.class,
                () -> driverRideService.cancelRide("other@ridemitra.com", 700L, new CancelRideRequest("Attempting unauthorized cancel"))
        );
    }

    @Test
    void updatesCompletesAndIncrementsDriverCompletedRidesCounter() {
        Ride ride = new Ride(
                approvedProfile,
                validVehicle,
                "DEL",
                "IGI Airport",
                "Terminal 3",
                "Pillar 4A",
                "South Extension",
                "South Delhi",
                Instant.now().plus(3, ChronoUnit.HOURS),
                3,
                2,
                new BigDecimal("480.00"),
                null
        );
        ReflectionTestUtils.setField(ride, "id", 800L);

        when(userRepository.findByEmail("driver@ridemitra.com")).thenReturn(Optional.of(activeDriver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(approvedProfile));
        when(vehicleRepository.findByDriverProfileId(10L)).thenReturn(Optional.of(validVehicle));
        when(rideRepository.findByIdWithDetails(800L)).thenReturn(Optional.of(ride));
        when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> inv.getArgument(0));

        DriverRideResponse updated = driverRideService.updateMyRide(
                "driver@ridemitra.com",
                800L,
                new UpdateRideRequest(null, "Pillar 6C", null, null, null, null, null, null, null, 2, null, new BigDecimal("500.00"), "Updated")
        );
        assertEquals(2, updated.totalOfferedSeats());
        assertEquals(new BigDecimal("500.00"), updated.farePerPassenger());

        DriverRideResponse started = driverRideService.updateRideStatus(
                "driver@ridemitra.com",
                800L,
                new UpdateRideStatusRequest(RideStatus.IN_PROGRESS)
        );
        assertEquals(RideStatus.IN_PROGRESS, started.status());

        DriverRideResponse completed = driverRideService.updateRideStatus(
                "driver@ridemitra.com",
                800L,
                new UpdateRideStatusRequest(RideStatus.COMPLETED)
        );
        assertEquals(RideStatus.COMPLETED, completed.status());
        assertEquals(1, approvedProfile.getCompletedRidesCount());
        verify(driverProfileRepository).save(approvedProfile);
    }
}
