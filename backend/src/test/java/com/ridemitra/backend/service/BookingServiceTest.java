package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.BookingResponse;
import com.ridemitra.backend.dto.CreateBookingRequest;
import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.repository.BookingRepository;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.PassengerProfileRepository;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PassengerProfileRepository passengerProfileRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private RideRepository rideRepository;

    @Mock
    private BookingRepository bookingRepository;

    private BookingService bookingService;
    private User passengerUser;
    private PassengerProfile passengerProfile;
    private Ride ride;

    @BeforeEach
    void setUp() {
        DriverIdentityResolver driverResolver = new DriverIdentityResolver(userRepository, driverProfileRepository);
        DriverVerificationService verificationService = new DriverVerificationService(driverResolver, vehicleRepository);
        AdminIdentityResolver adminResolver = new AdminIdentityResolver(userRepository);
        bookingService = new BookingService(
                userRepository,
                passengerProfileRepository,
                rideRepository,
                bookingRepository,
                verificationService,
                driverResolver,
                adminResolver,
                new BookingPricingService()
        );

        passengerUser = new User("Sneha", "passenger@test.com", "+919870000001", "h", UserRole.PASSENGER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(passengerUser, "id", 1L);
        passengerProfile = new PassengerProfile(passengerUser);
        ReflectionTestUtils.setField(passengerProfile, "id", 10L);

        User driverUser = new User("Suresh", "driver@test.com", "+919870000002", "h", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(driverUser, "id", 2L);
        DriverProfile driverProfile = new DriverProfile(driverUser, "DL0120200001234", LocalDate.now().plusYears(3));
        driverProfile.approve("Verified", Instant.now());
        ReflectionTestUtils.setField(driverProfile, "id", 20L);

        Vehicle vehicle = new Vehicle(
                driverProfile, "DL01AB1234", "Maruti", "Dzire", 2023, VehicleCategory.SEDAN,
                4, 3, "RC1122", "INS-1", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(vehicle, "id", 200L);

        ride = new Ride(
                driverProfile, vehicle, "DEL", "IGI", "T3", "Pillar 1",
                "Cyber City", "Gurugram", Instant.now().plus(3, ChronoUnit.HOURS),
                3, 2, new BigDecimal("500.00"), null
        );
        ReflectionTestUtils.setField(ride, "id", 500L);
    }

    @Test
    void createsPendingPaymentBookingReservesSeatsAndHandlesIdempotency() {
        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(passengerProfile));
        when(bookingRepository.findByIdempotencyKeyWithDetails("idem-booking-01")).thenReturn(Optional.empty());
        when(rideRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(ride));
        when(bookingRepository.existsByRideIdAndPassengerProfileIdAndStatusIn(any(), any(), any())).thenReturn(false);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            ReflectionTestUtils.setField(b, "id", 700L);
            return b;
        });

        BookingResponse response = bookingService.createBooking(
                "passenger@test.com",
                new CreateBookingRequest(500L, 2, 1, RideOptionType.SHARED_POOL, "idem-booking-01")
        );

        assertEquals(BookingStatus.PENDING_PAYMENT, response.status());
        assertEquals(2, response.seatsBooked());
        assertEquals(1, ride.getAvailableSeats());
        assertEquals(1, ride.getAvailableLuggageBags());
        assertEquals(new BigDecimal("100.00"), response.advanceAmount());
    }

    @Test
    void rejectsDuplicateBookingInsufficientSeatsAndCrossUserAccess() {
        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(passengerProfile));
        when(bookingRepository.findByIdempotencyKeyWithDetails(any())).thenReturn(Optional.empty());
        when(rideRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(ride));
        when(bookingRepository.existsByRideIdAndPassengerProfileIdAndStatusIn(any(), any(), any())).thenReturn(true);

        assertThrows(
                InvalidRequestException.class,
                () -> bookingService.createBooking(
                        "passenger@test.com",
                        new CreateBookingRequest(500L, 1, 1, RideOptionType.SHARED_POOL, "idem-dup-001")
                )
        );

        when(bookingRepository.existsByRideIdAndPassengerProfileIdAndStatusIn(any(), any(), any())).thenReturn(false);
        assertThrows(
                InvalidRequestException.class,
                () -> bookingService.createBooking(
                        "passenger@test.com",
                        new CreateBookingRequest(500L, 4, 1, RideOptionType.SHARED_POOL, "idem-over-001")
                )
        );

        // Cross-passenger access rejected
        User otherUser = new User("Other", "other@test.com", "+919870000099", "h", UserRole.PASSENGER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(otherUser, "id", 99L);
        PassengerProfile otherProfile = new PassengerProfile(otherUser);
        ReflectionTestUtils.setField(otherProfile, "id", 990L);
        Booking otherBooking = new Booking(
                "BK-RM-999", "idem-999", ride, otherProfile, RideOptionType.SHARED_POOL,
                1, 1, 1, new BigDecimal("500.00"), new BigDecimal("500.00"), null,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("500.00"),
                new BigDecimal("50.00"), new BigDecimal("450.00"), Instant.now().plus(10, ChronoUnit.MINUTES)
        );
        ReflectionTestUtils.setField(otherBooking, "id", 888L);
        when(bookingRepository.findByIdWithDetails(888L)).thenReturn(Optional.of(otherBooking));

        assertThrows(AccessDeniedException.class, () -> bookingService.getPassengerBooking("passenger@test.com", 888L));
    }

    @Test
    void expiresOverduePendingBookingsAndReleasesSeatsAndLuggage() {
        ride.reserveCapacity(2, 2);
        assertEquals(1, ride.getAvailableSeats());
        assertEquals(0, ride.getAvailableLuggageBags());

        Booking overdue = new Booking(
                "BK-RM-EXP1", "idem-exp-1", ride, passengerProfile, RideOptionType.SHARED_POOL,
                2, 2, 2, new BigDecimal("500.00"), new BigDecimal("1000.00"), null,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"),
                new BigDecimal("100.00"), new BigDecimal("900.00"), Instant.now().minus(1, ChronoUnit.MINUTES)
        );
        ReflectionTestUtils.setField(overdue, "id", 750L);

        when(bookingRepository.findExpiredPendingBookings(any(), any())).thenReturn(List.of(overdue));
        when(rideRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(ride));

        int count = bookingService.expireOverduePendingBookings();

        assertEquals(1, count);
        assertEquals(BookingStatus.EXPIRED, overdue.getStatus());
        assertEquals(3, ride.getAvailableSeats());
        assertEquals(2, ride.getAvailableLuggageBags());
        assertEquals(RideStatus.SCHEDULED, ride.getStatus());
        verify(rideRepository).save(ride);
    }
}
