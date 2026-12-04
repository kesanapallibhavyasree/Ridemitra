package com.ridemitra.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically expires unpaid PENDING_PAYMENT bookings whose 10-minute deadline has passed,
 * releasing reserved seats and luggage back to the ride.
 */
@Component
public class BookingExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(BookingExpiryScheduler.class);

    private final BookingService bookingService;

    public BookingExpiryScheduler(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @Scheduled(fixedDelayString = "${app.booking.expiry-check-interval-ms:30000}")
    public void expireOverdueBookings() {
        int expiredCount = bookingService.expireOverduePendingBookings();
        if (expiredCount > 0) {
            log.info("Expired {} overdue PENDING_PAYMENT booking(s) and released reserved capacity.", expiredCount);
        }
    }
}
