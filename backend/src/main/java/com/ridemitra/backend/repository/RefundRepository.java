package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.Refund;
import com.ridemitra.backend.entity.enums.RefundStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Refund} records.
 */
public interface RefundRepository extends BaseRepository<Refund, Long> {

    @Query("""
            SELECT rf FROM Refund rf
            JOIN FETCH rf.booking b
            JOIN FETCH b.passengerProfile pp
            JOIN FETCH pp.user pu
            LEFT JOIN FETCH rf.payment p
            WHERE rf.id = :refundId
            """)
    Optional<Refund> findByIdWithDetails(@Param("refundId") Long refundId);

    @Query("""
            SELECT rf FROM Refund rf
            JOIN FETCH rf.booking b
            LEFT JOIN FETCH rf.payment p
            WHERE b.id = :bookingId
            """)
    Optional<Refund> findByBookingIdWithDetails(@Param("bookingId") Long bookingId);

    boolean existsByBookingId(Long bookingId);

    @Query(
            value = """
                    SELECT rf FROM Refund rf
                    JOIN FETCH rf.booking b
                    LEFT JOIN FETCH rf.payment p
                    WHERE (:status IS NULL OR rf.status = :status)
                    """,
            countQuery = """
                    SELECT COUNT(rf) FROM Refund rf
                    WHERE (:status IS NULL OR rf.status = :status)
                    """
    )
    Page<Refund> findAllAdminFiltered(@Param("status") RefundStatus status, Pageable pageable);

    long countByStatus(RefundStatus status);

    @Query("SELECT COALESCE(SUM(rf.refundAmount), 0) FROM Refund rf WHERE rf.status = :status")
    BigDecimal sumRefundAmountByStatus(@Param("status") RefundStatus status);
}
