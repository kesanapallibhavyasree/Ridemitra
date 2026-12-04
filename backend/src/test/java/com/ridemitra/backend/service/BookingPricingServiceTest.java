package com.ridemitra.backend.service;

import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.RefundStatus;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BookingPricingServiceTest {

    private final BookingPricingService pricingService = new BookingPricingService();
    private Ride ride;
    private PassengerProfile passengerProfile;

    @BeforeEach
    void setUp() {
        User driverUser = new User("Driver", "d@test.com", "+919870000001", "h", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(driverUser, "id", 1L);
        DriverProfile driverProfile = new DriverProfile(driverUser, "DL0120200001234", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(driverProfile, "id", 10L);
        Vehicle vehicle = new Vehicle(
                driverProfile, "DL01AB1234", "Toyota", "Innova", 2023, VehicleCategory.SUV,
                5, // totalOfferedSeats = 4 (N-1)
                4, "RC1122", "INS-1", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(vehicle, "id", 100L);
        ride = new Ride(
                driverProfile, vehicle, "DEL", "IGI", "T3", "Pillar 1",
                "Cyber City", "Gurugram", Instant.now().plus(3, ChronoUnit.HOURS),
                4, 3, new BigDecimal("500.00"), null
        );
        ReflectionTestUtils.setField(ride, "id", 500L);

        User passengerUser = new User("Passenger", "p@test.com", "+919870000002", "h", UserRole.PASSENGER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(passengerUser, "id", 2L);
        passengerProfile = new PassengerProfile(passengerUser);
        ReflectionTestUtils.setField(passengerProfile, "id", 20L);
    }

    @Test
    void calculatesSharedPoolAndSolo10PricingCorrectly() {
        BookingPricingService.BookingPricingBreakdown shared =
                pricingService.calculateBookingPricing(ride, RideOptionType.SHARED_POOL, 2);

        assertEquals(2, shared.seatsToReserve());
        assertEquals(new BigDecimal("1000.00"), shared.originalAmount());
        assertNull(shared.discountCode());
        assertEquals(new BigDecimal("0.00"), shared.discountAmount());
        assertEquals(new BigDecimal("1000.00"), shared.finalAmount());
        assertEquals(new BigDecimal("100.00"), shared.advanceAmount());
        assertEquals(new BigDecimal("900.00"), shared.remainingAmount());

        // SOLO_RIDE multiplies farePerPassenger * totalOfferedSeats (500 * 4 = 2000), then applies 10% SOLO10 discount
        BookingPricingService.BookingPricingBreakdown solo =
                pricingService.calculateBookingPricing(ride, RideOptionType.SOLO_RIDE, 1);

        assertEquals(4, solo.seatsToReserve());
        assertEquals(new BigDecimal("2000.00"), solo.originalAmount());
        assertEquals("SOLO10", solo.discountCode());
        assertEquals(new BigDecimal("10.00"), solo.discountPercent());
        assertEquals(new BigDecimal("200.00"), solo.discountAmount());
        assertEquals(new BigDecimal("1800.00"), solo.finalAmount());
        assertEquals(new BigDecimal("180.00"), solo.advanceAmount());
        assertEquals(new BigDecimal("1620.00"), solo.remainingAmount());
    }

    @Test
    void calculatesFivePercentRefundOnlyWhenMoreThan60MinutesBeforeDepartureAndCappedAtPaidAmount() {
        BookingPricingService.BookingPricingBreakdown shared =
                pricingService.calculateBookingPricing(ride, RideOptionType.SHARED_POOL, 2);
        Booking booking = new Booking(
                "BK-RM-TEST0001", "idem-1", ride, passengerProfile, RideOptionType.SHARED_POOL,
                2, 2, 1, shared.unitFare(), shared.originalAmount(), shared.discountCode(),
                shared.discountPercent(), shared.discountAmount(), shared.finalAmount(),
                shared.advanceAmount(), shared.remainingAmount(), Instant.now().plus(10, ChronoUnit.MINUTES)
        );
        booking.recordPaidAmount(new BigDecimal("100.00"));

        // 90 minutes before departure -> 5% of 1000.00 = 50.00 (<= paid 100.00)
        BookingPricingService.RefundCalculation eligible = pricingService.calculateCancellationRefund(
                booking, ride.getDepartureTime().minus(90, ChronoUnit.MINUTES)
        );
        assertEquals(RefundStatus.INITIATED, eligible.initialStatus());
        assertEquals(new BigDecimal("50.00"), eligible.refundAmount());

        // Exactly 60 minutes before departure -> 0.00 refund
        BookingPricingService.RefundCalculation exactBoundary = pricingService.calculateCancellationRefund(
                booking, ride.getDepartureTime().minus(60, ChronoUnit.MINUTES)
        );
        assertEquals(RefundStatus.NOT_APPLICABLE, exactBoundary.initialStatus());
        assertEquals(new BigDecimal("0.00"), exactBoundary.refundAmount());

        // Refund capped at paidAmount if paidAmount < 5% of finalAmount
        Booking smallPaidBooking = new Booking(
                "BK-RM-TEST0002", "idem-2", ride, passengerProfile, RideOptionType.SHARED_POOL,
                2, 2, 1, shared.unitFare(), shared.originalAmount(), null,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"),
                new BigDecimal("100.00"), new BigDecimal("900.00"), Instant.now().plus(10, ChronoUnit.MINUTES)
        );
        smallPaidBooking.recordPaidAmount(new BigDecimal("20.00"));
        BookingPricingService.RefundCalculation capped = pricingService.calculateCancellationRefund(
                smallPaidBooking, ride.getDepartureTime().minus(120, ChronoUnit.MINUTES)
        );
        assertEquals(new BigDecimal("20.00"), capped.refundAmount());
    }
}
