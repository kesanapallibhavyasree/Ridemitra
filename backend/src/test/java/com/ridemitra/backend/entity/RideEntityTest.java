package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.exception.InvalidRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RideEntityTest {

    private DriverProfile driverProfile;
    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        User driverUser = new User(
                "Rajesh Kumar",
                "rajesh@ridemitra.com",
                "+919876543210",
                "hash",
                UserRole.DRIVER,
                UserStatus.ACTIVE
        );
        ReflectionTestUtils.setField(driverUser, "id", 1L);

        driverProfile = new DriverProfile(driverUser, "DL0120210001234", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(driverProfile, "id", 10L);

        vehicle = new Vehicle(
                driverProfile,
                "DL01AB1234",
                "Maruti Suzuki",
                "Dzire",
                2023,
                VehicleCategory.SEDAN,
                4, // N-1 allowed = 3
                3,
                "RC112233",
                "INS-1122",
                LocalDate.now().plusMonths(6),
                LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(vehicle, "id", 100L);
    }

    @Test
    void createsRideWithInitialAvailableSeatsEqualToOfferedSeatsAndEnforcesNMinusOne() {
        Ride ride = createSampleRide(3);

        assertEquals("DEL", ride.getSourceAirportCode());
        assertEquals(3, ride.getTotalOfferedSeats());
        assertEquals(3, ride.getAvailableSeats());
        assertEquals(0, ride.getReservedSeatsCount());
        assertEquals(RideStatus.SCHEDULED, ride.getStatus());

        // Exceeding N-1 capacity (4 > 3) must fail
        assertThrows(InvalidRequestException.class, () -> createSampleRide(4));
        assertThrows(InvalidRequestException.class, () -> createSampleRide(0));
    }

    @Test
    void reserveAndReleaseSeatsAutomaticallySynchronizeScheduledAndFullStatuses() {
        Ride ride = createSampleRide(3);

        ride.reserveSeats(2);
        assertEquals(1, ride.getAvailableSeats());
        assertEquals(2, ride.getReservedSeatsCount());
        assertEquals(RideStatus.SCHEDULED, ride.getStatus());

        ride.reserveSeats(1);
        assertEquals(0, ride.getAvailableSeats());
        assertEquals(RideStatus.FULL, ride.getStatus());

        // Cannot reserve more seats when FULL
        assertThrows(InvalidRequestException.class, () -> ride.reserveSeats(1));

        // Releasing a seat reopens the ride back to SCHEDULED
        ride.releaseSeats(1);
        assertEquals(1, ride.getAvailableSeats());
        assertEquals(RideStatus.SCHEDULED, ride.getStatus());

        // Cannot release beyond totalOfferedSeats
        assertThrows(InvalidRequestException.class, () -> ride.releaseSeats(3));
    }

    @Test
    void reconfiguringOfferedSeatsPreservesReservedSeatsAndBlocksUnderReduction() {
        Ride ride = createSampleRide(3);
        ride.reserveSeats(2); // 2 reserved, 1 available

        // Reducing below 2 reserved seats must fail
        assertThrows(InvalidRequestException.class, () -> ride.reconfigureOfferedSeats(1));

        // Reducing to 2 total offered seats leaves 0 available and transitions to FULL
        ride.reconfigureOfferedSeats(2);
        assertEquals(2, ride.getTotalOfferedSeats());
        assertEquals(0, ride.getAvailableSeats());
        assertEquals(RideStatus.FULL, ride.getStatus());

        // Increasing back to 3 restores 1 available and SCHEDULED
        ride.reconfigureOfferedSeats(3);
        assertEquals(3, ride.getTotalOfferedSeats());
        assertEquals(1, ride.getAvailableSeats());
        assertEquals(RideStatus.SCHEDULED, ride.getStatus());
    }

    @Test
    void enforcesTerminalStatesForCompletedAndCancelledRides() {
        Ride ride = createSampleRide(2);

        // Cannot complete before starting
        assertThrows(InvalidRequestException.class, () -> ride.completeRide(Instant.now()));

        ride.startRide(Instant.now());
        assertEquals(RideStatus.IN_PROGRESS, ride.getStatus());
        assertNotNull(ride.getStartedAt());

        // Cannot cancel or edit once IN_PROGRESS
        assertThrows(InvalidRequestException.class, () -> ride.cancelRide("Driver emergency", Instant.now()));
        assertThrows(InvalidRequestException.class, () -> ride.reconfigureOfferedSeats(1));

        ride.completeRide(Instant.now());
        assertEquals(RideStatus.COMPLETED, ride.getStatus());
        assertNotNull(ride.getCompletedAt());
        assertThrows(InvalidRequestException.class, () -> ride.setRideNotes("Late edit"));
        assertThrows(InvalidRequestException.class, () -> ride.startRide(Instant.now()));
        assertThrows(InvalidRequestException.class, () -> ride.cancelRide("Cancel after complete", Instant.now()));

        Ride cancelledRide = createSampleRide(2);
        cancelledRide.cancelRide("Vehicle maintenance issue", Instant.now());
        assertEquals(RideStatus.CANCELLED, cancelledRide.getStatus());
        assertNotNull(cancelledRide.getCancelledAt());
        assertThrows(InvalidRequestException.class, () -> cancelledRide.startRide(Instant.now()));
        assertThrows(InvalidRequestException.class, () -> cancelledRide.completeRide(Instant.now()));
        assertThrows(InvalidRequestException.class, () -> cancelledRide.cancelRide("Cancel again", Instant.now()));
        assertThrows(InvalidRequestException.class, () -> cancelledRide.updateFarePerPassenger(new BigDecimal("450.00")));
    }

    @Test
    void allowsFullToCancelledAndFullToInProgressTransitions() {
        Ride fullThenCancelled = createSampleRide(2);
        fullThenCancelled.reserveSeats(2);
        assertEquals(RideStatus.FULL, fullThenCancelled.getStatus());
        assertEquals(0, fullThenCancelled.getAvailableSeats());

        fullThenCancelled.cancelRide("Unexpected flight delay", Instant.now());
        assertEquals(RideStatus.CANCELLED, fullThenCancelled.getStatus());
        assertNotNull(fullThenCancelled.getCancelledAt());
        assertThrows(InvalidRequestException.class, () -> fullThenCancelled.startRide(Instant.now()));

        Ride fullThenCompleted = createSampleRide(2);
        fullThenCompleted.reserveSeats(2);
        assertEquals(RideStatus.FULL, fullThenCompleted.getStatus());

        fullThenCompleted.startRide(Instant.now());
        assertEquals(RideStatus.IN_PROGRESS, fullThenCompleted.getStatus());
        assertNotNull(fullThenCompleted.getStartedAt());

        fullThenCompleted.completeRide(Instant.now());
        assertEquals(RideStatus.COMPLETED, fullThenCompleted.getStatus());
        assertNotNull(fullThenCompleted.getCompletedAt());
    }

    private Ride createSampleRide(int seats) {
        return new Ride(
                driverProfile,
                vehicle,
                "del",
                "Indira Gandhi International Airport",
                "Terminal 3",
                "T3 Pillar 14B",
                "DLF Cyber City, Phase 2",
                "Gurugram, Haryana",
                Instant.now().plus(2, ChronoUnit.HOURS),
                seats,
                2,
                new BigDecimal("540.00"),
                "Non-smoking ride"
        );
    }
}
