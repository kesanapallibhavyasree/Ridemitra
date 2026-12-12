package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.Payment;
import com.ridemitra.backend.entity.enums.PaymentStatus;
import com.ridemitra.backend.entity.enums.PaymentType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Payment} records.
 */
public interface PaymentRepository extends BaseRepository<Payment, Long> {

    @Query("""
            SELECT p FROM Payment p
            LEFT JOIN FETCH p.booking b
            LEFT JOIN FETCH b.ride r
            LEFT JOIN FETCH b.passengerProfile pp
            LEFT JOIN FETCH pp.user pu
            LEFT JOIN FETCH p.rideRequest rr
            LEFT JOIN FETCH rr.passengerProfile rpp
            LEFT JOIN FETCH rpp.user rpu
            WHERE p.transactionReference = :txRef
            """)
    Optional<Payment> findByTransactionReferenceWithBooking(@Param("txRef") String transactionReference);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    Optional<Payment> findByGatewayOrderId(String gatewayOrderId);

    Optional<Payment> findByGatewayPaymentId(String gatewayPaymentId);

    List<Payment> findAllByBookingIdOrderByCreatedAtAsc(Long bookingId);

    List<Payment> findAllByRideRequestIdOrderByCreatedAtAsc(Long rideRequestId);

    Optional<Payment> findFirstByBookingIdAndPaymentTypeAndStatus(
            Long bookingId,
            PaymentType paymentType,
            PaymentStatus status
    );

    Optional<Payment> findFirstByRideRequestIdAndPaymentTypeAndStatus(
            Long rideRequestId,
            PaymentType paymentType,
            PaymentStatus status
    );

    Optional<Payment> findFirstByBookingIdAndStatusOrderByPaidAtDesc(
            Long bookingId,
            PaymentStatus status
    );

    Optional<Payment> findFirstByRideRequestIdAndStatusOrderByPaidAtDesc(
            Long rideRequestId,
            PaymentStatus status
    );

    @Query(
            value = """
                    SELECT p FROM Payment p
                    LEFT JOIN FETCH p.booking b
                    LEFT JOIN FETCH p.rideRequest rr
                    WHERE (:status IS NULL OR p.status = :status)
                    """,
            countQuery = """
                    SELECT COUNT(p) FROM Payment p
                    WHERE (:status IS NULL OR p.status = :status)
                    """
    )
    Page<Payment> findAllAdminFiltered(@Param("status") PaymentStatus status, Pageable pageable);

    long countByStatus(PaymentStatus status);

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.status IN :capturedStatuses")
    BigDecimal sumAmountByStatuses(@Param("capturedStatuses") List<PaymentStatus> capturedStatuses);
}
