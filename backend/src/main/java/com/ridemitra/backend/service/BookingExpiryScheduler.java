package com.ridemitra.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically expires unpaid bookings and overdue Path 2 ride-request allocations,
 * releasing reserved capacity or issuing full automatic advance refunds.
 */
@Component
public class BookingExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(BookingExpiryScheduler.class);

    private final BookingService bookingService;
    private final RideRequestService rideRequestService;

    public BookingExpiryScheduler(BookingService bookingService) {
        this.bookingService = bookingService;
        this.rideRequestService = null;
    }

    @Autowired
    public BookingExpiryScheduler(
            BookingService bookingService,
            ObjectProvider<RideRequestService> rideRequestServiceProvider
    ) {
        this.bookingService = bookingService;
        this.rideRequestService = rideRequestServiceProvider != null ? rideRequestServiceProvider.getIfAvailable() : null;
    }

    @Scheduled(fixedDelayString = "${app.booking.expiry-check-interval-ms:30000}")
    public void expireOverdueBookings() {
        int expiredBookings = bookingService.expireOverduePendingBookings();
        if (expiredBookings > 0) {
            log.info("Expired {} overdue PENDING_PAYMENT booking(s) and released reserved capacity.", expiredBookings);
        }
        if (rideRequestService != null) {
            int expiredRequests = rideRequestService.expireOverdueRideRequests();
            if (expiredRequests > 0) {
                log.info("Processed {} overdue Path 2 ride request expiry/allocation refund(s).", expiredRequests);
            }
        }
    }
}
