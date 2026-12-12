package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.InitiatePaymentRequest;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.PaymentResponse;
import com.ridemitra.backend.dto.PaymentWebhookRequest;
import com.ridemitra.backend.dto.VerifyPaymentRequest;
import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.Payment;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.Refund;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.RideRequest;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.PaymentStatus;
import com.ridemitra.backend.entity.enums.PaymentType;
import com.ridemitra.backend.entity.enums.RefundStatus;
import com.ridemitra.backend.entity.enums.RideRequestStatus;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.BookingRepository;
import com.ridemitra.backend.repository.PaymentRepository;
import com.ridemitra.backend.repository.RefundRepository;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.RideRequestRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.util.Optional;
import java.util.UUID;

/**
 * Service managing booking payment initiation, HMAC callback verification,
 * webhook idempotency, and automatic seat release on payment failure/expiry.
 * External gateway calls are never executed while holding database row locks.
 */
@Service
public class PaymentService {

    private static final int MAX_PAGE_SIZE = 100;

    private final BookingService bookingService;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final RideRepository rideRepository;
    private final PaymentGatewayClient paymentGatewayClient;
    private final AdminIdentityResolver adminIdentityResolver;
    private volatile RideRequestRepository rideRequestRepository;
    private volatile RideRequestService rideRequestService;

    public PaymentService(
            BookingService bookingService,
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository,
            RefundRepository refundRepository,
            RideRepository rideRepository,
            PaymentGatewayClient paymentGatewayClient,
            AdminIdentityResolver adminIdentityResolver
    ) {
        this.bookingService = bookingService;
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.rideRepository = rideRepository;
        this.paymentGatewayClient = paymentGatewayClient;
        this.adminIdentityResolver = adminIdentityResolver;
    }

    @Autowired
    public PaymentService(
            BookingService bookingService,
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository,
            RefundRepository refundRepository,
            RideRepository rideRepository,
            PaymentGatewayClient paymentGatewayClient,
            AdminIdentityResolver adminIdentityResolver,
            ObjectProvider<RideRequestRepository> rideRequestRepositoryProvider,
            ObjectProvider<RideRequestService> rideRequestServiceProvider
    ) {
        this(
                bookingService,
                bookingRepository,
                paymentRepository,
                refundRepository,
                rideRepository,
                paymentGatewayClient,
                adminIdentityResolver
        );
        this.rideRequestRepository = rideRequestRepositoryProvider != null ? rideRequestRepositoryProvider.getIfAvailable() : null;
        this.rideRequestService = rideRequestServiceProvider != null ? rideRequestServiceProvider.getIfAvailable() : null;
    }

    public PaymentResponse initiatePayment(String authenticatedEmail, InitiatePaymentRequest request) {
        BookingService.PassengerContext passenger = bookingService.resolveActivePassenger(authenticatedEmail);
        String idempotencyKey = request.idempotencyKey().trim();

        Optional<Payment> existingByKey = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existingByKey.isPresent()) {
            Payment existing = existingByKey.get();
            PassengerProfile keyOwner = existing.getBooking() != null
                    ? existing.getBooking().getPassengerProfile()
                    : (existing.getRideRequest() != null ? existing.getRideRequest().getPassengerProfile() : null);
            if (keyOwner == null || !keyOwner.getId().equals(passenger.profile().getId())) {
                throw new AccessDeniedException("Payment idempotency key belongs to another passenger.");
            }
            return PaymentResponse.from(existing);
        }

        Booking booking = bookingService.findBookingOrThrow(request.bookingId());
        if (!booking.getPassengerProfile().getId().equals(passenger.profile().getId())) {
            throw new AccessDeniedException("You do not have permission to pay for another passenger's booking.");
        }

        RideStatus rideStatus = booking.getRide().getStatus();
        if (rideStatus == RideStatus.CANCELLED || rideStatus == RideStatus.COMPLETED) {
            throw new InvalidRequestException("Cannot initiate payment for a ride in status: " + rideStatus + ".");
        }

        Instant now = Instant.now();
        if (booking.isPaymentExpired(now)) {
            bookingService.expireBookingIfOverdue(booking.getId(), now);
            throw new InvalidRequestException("Booking payment deadline (10 minutes) has expired; seats were released.");
        }

        BigDecimal payableAmount = resolveBackendPayableAmount(booking, request.paymentType());

        Optional<Payment> alreadyCaptured = paymentRepository.findFirstByBookingIdAndPaymentTypeAndStatus(
                booking.getId(),
                request.paymentType(),
                PaymentStatus.CAPTURED
        );
        if (alreadyCaptured.isPresent()) {
            throw new InvalidRequestException("Payment of type " + request.paymentType() + " is already CAPTURED for this booking.");
        }

        String transactionRef = generateTransactionReference();
        // External gateway order creation happens outside any database row lock
        PaymentGatewayClient.GatewayOrderResult orderResult = paymentGatewayClient.createOrder(
                transactionRef,
                payableAmount,
                "INR"
        );

        Payment payment = new Payment(
                transactionRef,
                idempotencyKey,
                booking,
                request.paymentType(),
                paymentGatewayClient.getProviderName(),
                orderResult.gatewayOrderId(),
                payableAmount,
                "INR"
        );

        Payment saved = paymentRepository.save(payment);
        return PaymentResponse.from(saved != null ? saved : payment, booking);
    }

    public PaymentResponse initiateRideRequestAdvancePayment(
            String authenticatedEmail,
            Long rideRequestId,
            String idempotencyKeyInput
    ) {
        if (rideRequestRepository == null || rideRequestService == null) {
            throw new IllegalStateException("RideRequestRepository is not initialized.");
        }
        BookingService.PassengerContext passenger = bookingService.resolveActivePassenger(authenticatedEmail);
        String idempotencyKey = idempotencyKeyInput.trim();

        Optional<Payment> existingByKey = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existingByKey.isPresent()) {
            Payment existing = existingByKey.get();
            PassengerProfile keyOwner = existing.getRideRequest() != null
                    ? existing.getRideRequest().getPassengerProfile()
                    : (existing.getBooking() != null ? existing.getBooking().getPassengerProfile() : null);
            if (keyOwner == null || !keyOwner.getId().equals(passenger.profile().getId())) {
                throw new AccessDeniedException("Payment idempotency key belongs to another passenger.");
            }
            return PaymentResponse.from(existing);
        }

        RideRequest rideRequest = rideRequestService.findRequestOrThrow(rideRequestId);
        if (!rideRequest.getPassengerProfile().getId().equals(passenger.profile().getId())) {
            throw new AccessDeniedException("You do not have permission to pay for another passenger's ride request.");
        }
        if (rideRequest.getStatus() != RideRequestStatus.DRIVER_ALLOCATION_PENDING) {
            throw new InvalidRequestException("Cannot pay advance deposit for a request in status: " + rideRequest.getStatus() + ".");
        }
        if (rideRequest.isAdvancePaid()) {
            throw new InvalidRequestException("Advance deposit has already been captured for this ride request.");
        }
        Instant now = Instant.now();
        if (rideRequest.isPaymentExpired(now)) {
            rideRequestService.expireOverdueRideRequests();
            throw new InvalidRequestException("Ride request advance payment deadline (10 minutes) has expired.");
        }

        Optional<Payment> alreadyCaptured = paymentRepository.findFirstByRideRequestIdAndPaymentTypeAndStatus(
                rideRequest.getId(),
                PaymentType.ADVANCE_DEPOSIT,
                PaymentStatus.CAPTURED
        );
        if (alreadyCaptured.isPresent()) {
            throw new InvalidRequestException("ADVANCE_DEPOSIT payment is already CAPTURED for this ride request.");
        }

        String transactionRef = generateTransactionReference();
        PaymentGatewayClient.GatewayOrderResult orderResult = paymentGatewayClient.createOrder(
                transactionRef,
                rideRequest.getAdvanceAmount(),
                "INR"
        );

        Payment payment = new Payment(
                transactionRef,
                idempotencyKey,
                rideRequest,
                PaymentType.ADVANCE_DEPOSIT,
                paymentGatewayClient.getProviderName(),
                orderResult.gatewayOrderId(),
                rideRequest.getAdvanceAmount(),
                "INR"
        );

        Payment saved = paymentRepository.save(payment);
        return PaymentResponse.from(saved != null ? saved : payment, null, rideRequest);
    }

    @Transactional(noRollbackFor = InvalidRequestException.class)
    public PaymentResponse verifyPayment(String authenticatedEmail, VerifyPaymentRequest request) {
        BookingService.PassengerContext passenger = bookingService.resolveActivePassenger(authenticatedEmail);
        Payment payment = paymentRepository.findByTransactionReferenceWithBooking(request.transactionReference().trim())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Payment not found for transaction reference: " + request.transactionReference()
                ));

        Booking booking = payment.getBooking();
        RideRequest rideRequest = payment.getRideRequest();
        PassengerProfile ownerProfile = booking != null
                ? booking.getPassengerProfile()
                : (rideRequest != null ? rideRequest.getPassengerProfile() : null);

        if (ownerProfile == null || !ownerProfile.getId().equals(passenger.profile().getId())) {
            throw new AccessDeniedException("You do not have permission to verify another passenger's payment.");
        }

        if (payment.getStatus() == PaymentStatus.CAPTURED
                || payment.getStatus() == PaymentStatus.REFUNDED
                || payment.getStatus() == PaymentStatus.PARTIALLY_REFUNDED) {
            return PaymentResponse.from(payment);
        }

        if (!request.gatewayOrderId().equals(payment.getGatewayOrderId())) {
            throw new InvalidRequestException("Gateway order ID does not match the initiated payment.");
        }

        boolean validSignature = paymentGatewayClient.verifyPaymentSignature(
                request.gatewayOrderId(),
                request.gatewayPaymentId(),
                request.gatewaySignature()
        );
        if (!validSignature) {
            payment.markFailed("Invalid gateway HMAC signature.");
            paymentRepository.save(payment);
            if (booking != null) {
                releaseSeatsOnFailedPendingBooking(booking);
            }
            throw new InvalidRequestException("Invalid payment gateway signature.");
        }

        Optional<Payment> duplicateGatewayPayment = paymentRepository.findByGatewayPaymentId(request.gatewayPaymentId());
        if (duplicateGatewayPayment.isPresent()
                && !duplicateGatewayPayment.get().getId().equals(payment.getId())) {
            throw new InvalidRequestException("Gateway payment ID has already been processed.");
        }

        Instant now = Instant.now();
        if (booking == null && rideRequest != null) {
            RideRequest lockedReq = rideRequestRepository.findByIdForUpdate(rideRequest.getId()).orElse(rideRequest);
            if (lockedReq.isPaymentExpired(now)) {
                payment.markFailed("Payment arrived after the 10-minute request deadline.");
                paymentRepository.save(payment);
                lockedReq.expireUnpaid("Advance payment deadline (10 minutes) expired.", now);
                rideRequestRepository.save(lockedReq);
                throw new InvalidRequestException("Ride request payment deadline expired.");
            }
            if (lockedReq.getStatus().isTerminal() || lockedReq.isAdvancePaid()) {
                throw new InvalidRequestException("Ride request is no longer eligible for advance capture.");
            }
            Optional<Payment> existingReqCapture = paymentRepository.findFirstByRideRequestIdAndPaymentTypeAndStatus(
                    lockedReq.getId(),
                    payment.getPaymentType(),
                    PaymentStatus.CAPTURED
            );
            if (existingReqCapture.isPresent() && !existingReqCapture.get().getId().equals(payment.getId())) {
                payment.markFailed("Duplicate payment capture prevented for ride request.");
                paymentRepository.save(payment);
                throw new InvalidRequestException("Advance deposit is already CAPTURED for this ride request.");
            }
            Instant allocationDeadline = rideRequestService.computeAllocationDeadline(lockedReq.getDepartureTime(), now);
            payment.markCaptured(request.gatewayPaymentId(), now);
            lockedReq.recordAdvancePayment(payment.getAmount(), now, allocationDeadline);
            rideRequestRepository.save(lockedReq);
            Payment saved = paymentRepository.save(payment);
            return PaymentResponse.from(saved != null ? saved : payment, null, lockedReq);
        }

        Ride ride = rideRepository.findByIdForUpdate(booking.getRide().getId()).orElse(booking.getRide());

        if (booking.isPaymentExpired(now)) {
            payment.markFailed("Payment arrived after the 10-minute booking deadline.");
            paymentRepository.save(payment);
            releaseSeatsAndExpireBooking(booking.getId(), now);
            throw new InvalidRequestException("Booking payment deadline expired; reserved seats have been released.");
        }

        if (ride.getStatus() == RideStatus.CANCELLED || ride.getStatus() == RideStatus.COMPLETED) {
            throw new InvalidRequestException("Cannot capture payment for a ride in status: " + ride.getStatus() + ".");
        }

        if (booking.getStatus().isTerminal()) {
            throw new InvalidRequestException("Cannot capture payment for a booking in terminal status: " + booking.getStatus());
        }

        Optional<Payment> existingTypeCapture = paymentRepository.findFirstByBookingIdAndPaymentTypeAndStatus(
                booking.getId(),
                payment.getPaymentType(),
                PaymentStatus.CAPTURED
        );
        if (existingTypeCapture.isPresent() && !existingTypeCapture.get().getId().equals(payment.getId())) {
            payment.markFailed("Duplicate payment capture prevented; " + payment.getPaymentType() + " is already captured.");
            paymentRepository.save(payment);
            throw new InvalidRequestException(payment.getPaymentType() + " payment is already CAPTURED for this booking.");
        }
        if (booking.getPaidAmount().add(payment.getAmount()).compareTo(booking.getFinalAmount()) > 0) {
            payment.markFailed("Payment capture would exceed total booking fare.");
            paymentRepository.save(payment);
            throw new InvalidRequestException("Captured payment total cannot exceed the final booking fare.");
        }

        payment.markCaptured(request.gatewayPaymentId(), now);
        booking.recordPaidAmount(payment.getAmount());
        if (booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
            booking.confirm(now);
        }

        bookingRepository.save(booking);
        Payment saved = paymentRepository.save(payment);
        return PaymentResponse.from(saved != null ? saved : payment, booking);
    }

    @Transactional
    public PaymentResponse handleWebhook(String signatureHeader, String rawPayload, PaymentWebhookRequest webhookRequest) {
        if (!paymentGatewayClient.verifyWebhookSignature(rawPayload, signatureHeader)) {
            throw new AccessDeniedException("Invalid webhook HMAC signature.");
        }

        Payment payment = paymentRepository.findByTransactionReferenceWithBooking(webhookRequest.transactionReference().trim())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Payment not found for transaction reference: " + webhookRequest.transactionReference()
                ));

        if (!webhookRequest.gatewayOrderId().equals(payment.getGatewayOrderId())) {
            throw new InvalidRequestException("Webhook gateway order ID mismatch.");
        }

        String eventType = webhookRequest.eventType().trim().toUpperCase(Locale.ROOT);
        if ("PAYMENT_CAPTURED".equals(eventType)) {
            if (payment.getStatus() == PaymentStatus.CAPTURED
                    || payment.getStatus() == PaymentStatus.REFUNDED
                    || payment.getStatus() == PaymentStatus.PARTIALLY_REFUNDED) {
                return PaymentResponse.from(payment);
            }
            if (webhookRequest.gatewayPaymentId() == null || webhookRequest.gatewayPaymentId().isBlank()) {
                throw new InvalidRequestException("Gateway payment ID is required for PAYMENT_CAPTURED webhook.");
            }
            String gatewayPaymentId = webhookRequest.gatewayPaymentId().trim();
            Optional<Payment> duplicateGatewayPayment = paymentRepository.findByGatewayPaymentId(gatewayPaymentId);
            if (duplicateGatewayPayment.isPresent()
                    && !duplicateGatewayPayment.get().getId().equals(payment.getId())) {
                throw new InvalidRequestException("Gateway payment ID has already been processed.");
            }

            Booking booking = payment.getBooking();
            Instant now = Instant.now();
            if (booking == null && payment.getRideRequest() != null) {
                RideRequest lockedReq = rideRequestRepository.findByIdForUpdate(payment.getRideRequest().getId())
                        .orElse(payment.getRideRequest());
                if (lockedReq.isPaymentExpired(now)) {
                    lockedReq.expireUnpaid("Advance payment deadline (10 minutes) expired.", now);
                    rideRequestRepository.save(lockedReq);
                }
                if (lockedReq.getStatus().isTerminal() || lockedReq.isAdvancePaid()) {
                    payment.markCaptured(gatewayPaymentId, now);
                    reconcileLateRideRequestCapture(payment, lockedReq, now);
                    Payment saved = paymentRepository.save(payment);
                    return PaymentResponse.from(saved != null ? saved : payment);
                }
                Instant allocationDeadline = rideRequestService.computeAllocationDeadline(lockedReq.getDepartureTime(), now);
                payment.markCaptured(gatewayPaymentId, now);
                lockedReq.recordAdvancePayment(payment.getAmount(), now, allocationDeadline);
                rideRequestRepository.save(lockedReq);
                Payment saved = paymentRepository.save(payment);
                return PaymentResponse.from(saved != null ? saved : payment);
            }
            Ride ride = rideRepository.findByIdForUpdate(booking.getRide().getId()).orElse(booking.getRide());

            if (booking.isPaymentExpired(now)) {
                if (ride.getStatus().isEditable()) {
                    ride.releaseCapacity(booking.getSeatsBooked(), booking.getLuggageBagsBooked());
                    rideRepository.save(ride);
                }
                booking.expire("Payment deadline (10 minutes) expired.", now);
                bookingRepository.save(booking);
            }

            Optional<Payment> existingTypeCapture = paymentRepository.findFirstByBookingIdAndPaymentTypeAndStatus(
                    booking.getId(),
                    payment.getPaymentType(),
                    PaymentStatus.CAPTURED
            );
            boolean duplicateTypeOrOverpay = (existingTypeCapture.isPresent()
                    && !existingTypeCapture.get().getId().equals(payment.getId()))
                    || booking.getPaidAmount().add(payment.getAmount()).compareTo(booking.getFinalAmount()) > 0;

            boolean bookingIneligible = booking.getStatus().isTerminal()
                    || ride.getStatus() == RideStatus.CANCELLED
                    || ride.getStatus() == RideStatus.COMPLETED
                    || duplicateTypeOrOverpay;

            if (bookingIneligible) {
                payment.markCaptured(gatewayPaymentId, now);
                reconcileLateOrIneligibleCapture(payment, booking, now);
                Payment saved = paymentRepository.save(payment);
                return PaymentResponse.from(saved != null ? saved : payment);
            }

            payment.markCaptured(gatewayPaymentId, now);
            booking.recordPaidAmount(payment.getAmount());
            if (booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
                booking.confirm(now);
            }
            bookingRepository.save(booking);
            Payment saved = paymentRepository.save(payment);
            return PaymentResponse.from(saved != null ? saved : payment);
        }

        if ("PAYMENT_FAILED".equals(eventType)) {
            if (payment.getStatus() == PaymentStatus.FAILED
                    || payment.getStatus() == PaymentStatus.CAPTURED
                    || payment.getStatus() == PaymentStatus.REFUNDED
                    || payment.getStatus() == PaymentStatus.PARTIALLY_REFUNDED) {
                return PaymentResponse.from(payment);
            }
            String failureReason = webhookRequest.failureReason() != null && !webhookRequest.failureReason().isBlank()
                    ? webhookRequest.failureReason()
                    : "Payment failed at gateway.";
            payment.markFailed(failureReason);
            Payment saved = paymentRepository.save(payment);
            if (payment.getBooking() != null) {
                releaseSeatsOnFailedPendingBooking(payment.getBooking());
            }
            return PaymentResponse.from(saved != null ? saved : payment);
        }

        throw new InvalidRequestException("Unsupported webhook event type: " + webhookRequest.eventType());
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentsForPassengerBooking(String authenticatedEmail, Long bookingId) {
        BookingService.PassengerContext passenger = bookingService.resolveActivePassenger(authenticatedEmail);
        Booking booking = bookingService.findBookingOrThrow(bookingId);
        if (!booking.getPassengerProfile().getId().equals(passenger.profile().getId())) {
            throw new AccessDeniedException("You do not have permission to view payments for another passenger's booking.");
        }
        return paymentRepository.findAllByBookingIdOrderByCreatedAtAsc(bookingId).stream()
                .map(PaymentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PagedResponse<PaymentResponse> listAllPaymentsAdmin(
            String adminEmail,
            PaymentStatus status,
            int page,
            int size
    ) {
        adminIdentityResolver.resolveActiveAdmin(adminEmail);
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("Invalid pagination parameters.");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<Payment> payments = paymentRepository.findAllAdminFiltered(status, pageable);
        return PagedResponse.from(payments, PaymentResponse::from);
    }

    private BigDecimal resolveBackendPayableAmount(Booking booking, PaymentType paymentType) {
        if (paymentType == PaymentType.ADVANCE_DEPOSIT) {
            if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
                throw new InvalidRequestException("Advance deposit can only be initiated for PENDING_PAYMENT bookings.");
            }
            return booking.getAdvanceAmount();
        }
        if (paymentType == PaymentType.REMAINING_BALANCE) {
            if (booking.getStatus() != BookingStatus.CONFIRMED) {
                throw new InvalidRequestException("Remaining balance can only be paid after booking is CONFIRMED.");
            }
            BigDecimal due = booking.getFinalAmount().subtract(booking.getPaidAmount()).max(BigDecimal.ZERO);
            if (due.compareTo(BigDecimal.ZERO) <= 0) {
                throw new InvalidRequestException("Booking balance is already fully paid.");
            }
            return due;
        }
        throw new InvalidRequestException("Unsupported payment type: " + paymentType);
    }

    private void releaseSeatsOnFailedPendingBooking(Booking booking) {
        if (booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
            Ride ride = rideRepository.findByIdForUpdate(booking.getRide().getId()).orElse(booking.getRide());
            if (ride.getStatus().isEditable()) {
                ride.releaseCapacity(booking.getSeatsBooked(), booking.getLuggageBagsBooked());
                rideRepository.save(ride);
            }
            booking.cancel("Payment failed; reserved seats released.", booking.getPassengerProfile().getUser().getId(), Instant.now());
            bookingRepository.save(booking);
        }
    }

    private void releaseSeatsAndExpireBooking(Long bookingId, Instant now) {
        Booking booking = bookingRepository.findByIdWithDetails(bookingId).orElse(null);
        if (booking != null && booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
            Ride ride = rideRepository.findByIdForUpdate(booking.getRide().getId()).orElse(booking.getRide());
            if (ride.getStatus().isEditable()) {
                ride.releaseCapacity(booking.getSeatsBooked(), booking.getLuggageBagsBooked());
                rideRepository.save(ride);
            }
            booking.expire("Payment deadline (10 minutes) expired.", now);
            bookingRepository.save(booking);
        }
    }

    private void reconcileLateOrIneligibleCapture(Payment payment, Booking booking, Instant now) {
        if (refundRepository.existsByBookingId(booking.getId())) {
            return;
        }
        String refundRef = "RF-REC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        Refund refund = new Refund(
                refundRef,
                booking,
                payment,
                payment.getAmount(),
                new BigDecimal("100.00"),
                RefundStatus.INITIATED,
                "Automatic reconciliation refund for late or ineligible payment capture."
        );
        PaymentGatewayClient.GatewayRefundResult gatewayResult = paymentGatewayClient.initiateRefund(
                payment.getGatewayPaymentId(),
                payment.getAmount(),
                refundRef
        );
        if (gatewayResult.success()) {
            refund.markProcessed(gatewayResult.gatewayRefundId(), now);
            payment.markRefunded(false);
        } else {
            refund.markFailed(gatewayResult.failureReason());
        }
        refundRepository.save(refund);
    }

    private void reconcileLateRideRequestCapture(Payment payment, RideRequest rideRequest, Instant now) {
        if (refundRepository.existsByRideRequestId(rideRequest.getId())) {
            return;
        }
        String refundRef = "RF-REC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        Refund refund = Refund.forRideRequest(
                refundRef,
                rideRequest,
                payment,
                payment.getAmount(),
                new BigDecimal("100.00"),
                RefundStatus.INITIATED,
                "Automatic reconciliation refund for late or ineligible ride request payment capture."
        );
        PaymentGatewayClient.GatewayRefundResult gatewayResult = paymentGatewayClient.initiateRefund(
                payment.getGatewayPaymentId(),
                payment.getAmount(),
                refundRef
        );
        if (gatewayResult.success()) {
            refund.markProcessed(gatewayResult.gatewayRefundId(), now);
            payment.markRefunded(false);
        } else {
            refund.markFailed(gatewayResult.failureReason());
        }
        refundRepository.save(refund);
    }

    private String generateTransactionReference() {
        return "PAY-RM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }
}
