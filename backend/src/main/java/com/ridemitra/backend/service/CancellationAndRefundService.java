package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.BookingCancellationResponse;
import com.ridemitra.backend.dto.BookingResponse;
import com.ridemitra.backend.dto.CancelBookingRequest;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.RefundResponse;
import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.Payment;
import com.ridemitra.backend.entity.Refund;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.AdminActionType;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.PaymentStatus;
import com.ridemitra.backend.entity.enums.RefundStatus;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.BookingRepository;
import com.ridemitra.backend.repository.PaymentRepository;
import com.ridemitra.backend.repository.RefundRepository;
import com.ridemitra.backend.repository.RideRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Service handling booking cancellations, transactional seat/luggage release,
 * >60-minute 5% refund eligibility, duplicate refund prevention, and safe retries.
 */
@Service
public class CancellationAndRefundService {

    private static final int MAX_PAGE_SIZE = 100;

    private final BookingService bookingService;
    private final BookingPricingService bookingPricingService;
    private final BookingRepository bookingRepository;
    private final RideRepository rideRepository;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final PaymentGatewayClient paymentGatewayClient;
    private final AdminIdentityResolver adminIdentityResolver;
    private final AdminActivityService adminActivityService;

    public CancellationAndRefundService(
            BookingService bookingService,
            BookingPricingService bookingPricingService,
            BookingRepository bookingRepository,
            RideRepository rideRepository,
            PaymentRepository paymentRepository,
            RefundRepository refundRepository,
            PaymentGatewayClient paymentGatewayClient,
            AdminIdentityResolver adminIdentityResolver,
            AdminActivityService adminActivityService
    ) {
        this.bookingService = bookingService;
        this.bookingPricingService = bookingPricingService;
        this.bookingRepository = bookingRepository;
        this.rideRepository = rideRepository;
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.paymentGatewayClient = paymentGatewayClient;
        this.adminIdentityResolver = adminIdentityResolver;
        this.adminActivityService = adminActivityService;
    }

    @Transactional
    public BookingCancellationResponse cancelBookingByPassenger(
            String authenticatedEmail,
            Long bookingId,
            CancelBookingRequest request
    ) {
        BookingService.PassengerContext passenger = bookingService.resolveActivePassenger(authenticatedEmail);
        Booking booking = bookingService.findBookingOrThrow(bookingId);
        if (!booking.getPassengerProfile().getId().equals(passenger.profile().getId())) {
            throw new AccessDeniedException("You do not have permission to cancel another passenger's booking.");
        }
        return executeCancellation(booking, passenger.user().getId(), request.reason());
    }

    @Transactional
    public BookingCancellationResponse cancelBookingByAdmin(
            String adminEmail,
            Long bookingId,
            CancelBookingRequest request
    ) {
        User admin = adminIdentityResolver.resolveActiveAdmin(adminEmail);
        Booking booking = bookingService.findBookingOrThrow(bookingId);
        String previousState = booking.getStatus().name();

        BookingCancellationResponse response = executeCancellation(booking, admin.getId(), request.reason());

        adminActivityService.recordAction(
                admin,
                AdminActionType.BOOKING_CANCELLED,
                "BOOKING",
                booking.getId(),
                booking.getPassengerProfile().getUser().getId(),
                previousState,
                booking.getStatus().name(),
                request.reason().trim()
        );
        return response;
    }

    @Transactional
    public RefundResponse retryFailedRefund(String adminEmail, Long refundId) {
        User admin = adminIdentityResolver.resolveActiveAdmin(adminEmail);
        Refund refund = refundRepository.findByIdWithDetails(refundId)
                .orElseThrow(() -> new ResourceNotFoundException("Refund not found with ID: " + refundId));

        if (refund.getStatus() == RefundStatus.PROCESSED) {
            throw new InvalidRequestException("Refund has already been PROCESSED and cannot be duplicated.");
        }
        if (refund.getStatus() == RefundStatus.NOT_APPLICABLE) {
            throw new InvalidRequestException("Refund is NOT_APPLICABLE and cannot be retried.");
        }

        String previousStatus = refund.getStatus().name();
        String gatewayPaymentId = refund.getPayment() != null ? refund.getPayment().getGatewayPaymentId() : null;
        PaymentGatewayClient.GatewayRefundResult gatewayResult = paymentGatewayClient.initiateRefund(
                gatewayPaymentId,
                refund.getRefundAmount(),
                refund.getRefundReference()
        );

        if (gatewayResult.success()) {
            refund.markProcessed(gatewayResult.gatewayRefundId(), Instant.now());
            if (refund.getPayment() != null) {
                boolean partial = refund.getRefundAmount().compareTo(refund.getPayment().getAmount()) < 0;
                refund.getPayment().markRefunded(partial);
                paymentRepository.save(refund.getPayment());
            }
        } else {
            refund.markFailed(gatewayResult.failureReason());
        }

        Refund saved = refundRepository.save(refund);
        Refund effective = saved != null ? saved : refund;

        Long targetUserId = effective.getBooking() != null
                ? effective.getBooking().getPassengerProfile().getUser().getId()
                : effective.getRideRequest().getPassengerProfile().getUser().getId();

        adminActivityService.recordAction(
                admin,
                AdminActionType.REFUND_RETRIED,
                "REFUND",
                effective.getId(),
                targetUserId,
                previousStatus,
                effective.getStatus().name(),
                effective.getStatus() == RefundStatus.PROCESSED ? "Refund retry succeeded" : effective.getFailureReason()
        );

        return RefundResponse.from(effective);
    }

    @Transactional(readOnly = true)
    public RefundResponse getRefundForPassengerBooking(String authenticatedEmail, Long bookingId) {
        BookingService.PassengerContext passenger = bookingService.resolveActivePassenger(authenticatedEmail);
        Booking booking = bookingService.findBookingOrThrow(bookingId);
        if (!booking.getPassengerProfile().getId().equals(passenger.profile().getId())) {
            throw new AccessDeniedException("You do not have permission to view refund details for another passenger's booking.");
        }
        Refund refund = refundRepository.findByBookingIdWithDetails(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("No refund record found for booking ID: " + bookingId));
        return RefundResponse.from(refund);
    }

    @Transactional(readOnly = true)
    public PagedResponse<RefundResponse> listAllRefundsAdmin(
            String adminEmail,
            RefundStatus status,
            int page,
            int size
    ) {
        adminIdentityResolver.resolveActiveAdmin(adminEmail);
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("Invalid pagination parameters.");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<Refund> refunds = refundRepository.findAllAdminFiltered(status, pageable);
        return PagedResponse.from(refunds, RefundResponse::from);
    }

    /**
     * Cascades driver-initiated ride cancellation to all PENDING_PAYMENT and CONFIRMED bookings:
     * - Releases reserved seats and luggage while the ride is still editable.
     * - Cancels pending bookings without creating refunds.
     * - Cancels confirmed bookings and issues a 100% refund of paidAmount (independent of the
     *   passenger-initiated 60-minute cutoff), preserving duplicate-refund protection and safe retries.
     */
    @Transactional
    public void cancelActiveBookingsForDriverRide(Ride ride, Long driverUserId, String reason, Instant now) {
        List<Booking> activeBookings = bookingRepository.findAllByRideIdAndStatusInWithDetails(
                ride.getId(),
                List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED)
        );
        if (activeBookings == null || activeBookings.isEmpty()) {
            return;
        }

        Instant effectiveNow = now != null ? now : Instant.now();
        String bookingReason = "Ride cancelled by driver: " + reason;

        for (Booking booking : activeBookings) {
            if (ride.getStatus().isEditable()) {
                ride.releaseCapacity(booking.getSeatsBooked(), booking.getLuggageBagsBooked());
            }
            booking.cancel(bookingReason, driverUserId, effectiveNow);
            Booking savedBooking = bookingRepository.save(booking);
            Booking effectiveBooking = savedBooking != null ? savedBooking : booking;

            BigDecimal paidAmount = effectiveBooking.getPaidAmount() != null
                    ? effectiveBooking.getPaidAmount()
                    : BigDecimal.ZERO;

            if (paidAmount.compareTo(BigDecimal.ZERO) > 0
                    && !refundRepository.existsByBookingId(effectiveBooking.getId())) {
                Payment capturedPayment = paymentRepository
                        .findFirstByBookingIdAndStatusOrderByPaidAtDesc(effectiveBooking.getId(), PaymentStatus.CAPTURED)
                        .orElse(null);

                Refund refund = new Refund(
                        generateRefundReference(),
                        effectiveBooking,
                        capturedPayment,
                        paidAmount,
                        new BigDecimal("100.00"),
                        RefundStatus.INITIATED,
                        bookingReason
                );

                String gatewayPaymentId = capturedPayment != null ? capturedPayment.getGatewayPaymentId() : null;
                PaymentGatewayClient.GatewayRefundResult gatewayResult = paymentGatewayClient.initiateRefund(
                        gatewayPaymentId,
                        paidAmount,
                        refund.getRefundReference()
                );
                if (gatewayResult.success()) {
                    refund.markProcessed(gatewayResult.gatewayRefundId(), effectiveNow);
                    if (capturedPayment != null) {
                        capturedPayment.markRefunded(false);
                        paymentRepository.save(capturedPayment);
                    }
                } else {
                    refund.markFailed(gatewayResult.failureReason());
                }
                refundRepository.save(refund);
            }
        }
    }

    private BookingCancellationResponse executeCancellation(Booking booking, Long actorUserId, String rawReason) {
        if (booking.getStatus().isTerminal()) {
            throw new InvalidRequestException("Booking is already in terminal status: " + booking.getStatus() + ".");
        }
        if (refundRepository.existsByBookingId(booking.getId())) {
            throw new InvalidRequestException("A cancellation refund record already exists for this booking.");
        }

        Ride ride = rideRepository.findByIdForUpdate(booking.getRide().getId())
                .orElse(booking.getRide());

        if (ride.getStatus() == RideStatus.IN_PROGRESS || ride.getStatus() == RideStatus.COMPLETED) {
            throw new InvalidRequestException("Cannot cancel a booking once the ride is IN_PROGRESS or COMPLETED.");
        }

        Instant now = Instant.now();
        String reason = rawReason.trim();
        if (reason.length() < 10 || reason.length() > 255) {
            throw new InvalidRequestException("Cancellation reason must be between 10 and 255 characters.");
        }

        if (ride.getStatus().isEditable()) {
            ride.releaseCapacity(booking.getSeatsBooked(), booking.getLuggageBagsBooked());
            rideRepository.save(ride);
        }

        booking.cancel(reason, actorUserId, now);
        Booking savedBooking = bookingRepository.save(booking);
        Booking effectiveBooking = savedBooking != null ? savedBooking : booking;

        BookingPricingService.RefundCalculation calc =
                bookingPricingService.calculateCancellationRefund(effectiveBooking, now);

        Payment capturedPayment = paymentRepository
                .findFirstByBookingIdAndStatusOrderByPaidAtDesc(effectiveBooking.getId(), PaymentStatus.CAPTURED)
                .orElse(null);

        Refund refund = new Refund(
                generateRefundReference(),
                effectiveBooking,
                capturedPayment,
                calc.refundAmount(),
                calc.refundPercentage(),
                calc.initialStatus(),
                reason
        );

        if (calc.initialStatus() == RefundStatus.INITIATED) {
            String gatewayPaymentId = capturedPayment != null ? capturedPayment.getGatewayPaymentId() : null;
            PaymentGatewayClient.GatewayRefundResult gatewayResult = paymentGatewayClient.initiateRefund(
                    gatewayPaymentId,
                    calc.refundAmount(),
                    refund.getRefundReference()
            );
            if (gatewayResult.success()) {
                refund.markProcessed(gatewayResult.gatewayRefundId(), now);
                if (capturedPayment != null) {
                    boolean partial = calc.refundAmount().compareTo(capturedPayment.getAmount()) < 0;
                    capturedPayment.markRefunded(partial);
                    paymentRepository.save(capturedPayment);
                }
            } else {
                refund.markFailed(gatewayResult.failureReason());
            }
        }

        Refund savedRefund = refundRepository.save(refund);
        Refund effectiveRefund = savedRefund != null ? savedRefund : refund;

        String message = effectiveRefund.getStatus() == RefundStatus.NOT_APPLICABLE
                ? "Booking cancelled and reserved seats released. No refund applicable."
                : "Booking cancelled, reserved seats released, and refund status is " + effectiveRefund.getStatus() + ".";

        return new BookingCancellationResponse(
                BookingResponse.from(effectiveBooking),
                RefundResponse.from(effectiveRefund),
                message
        );
    }

    private String generateRefundReference() {
        return "RFD-RM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }
}
