package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.enums.BookingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Booking} records.
 */
public interface BookingRepository extends BaseRepository<Booking, Long> {

    @Query("""
            SELECT b FROM Booking b
            JOIN FETCH b.ride r
            JOIN FETCH r.driverProfile d
            JOIN FETCH d.user du
            JOIN FETCH r.vehicle v
            JOIN FETCH b.passengerProfile p
            JOIN FETCH p.user pu
            WHERE b.id = :bookingId
            """)
    Optional<Booking> findByIdWithDetails(@Param("bookingId") Long bookingId);

    @Query("""
            SELECT b FROM Booking b
            JOIN FETCH b.ride r
            JOIN FETCH r.driverProfile d
            JOIN FETCH d.user du
            JOIN FETCH r.vehicle v
            JOIN FETCH b.passengerProfile p
            JOIN FETCH p.user pu
            WHERE b.idempotencyKey = :idempotencyKey
            """)
    Optional<Booking> findByIdempotencyKeyWithDetails(@Param("idempotencyKey") String idempotencyKey);

    boolean existsByRideIdAndPassengerProfileIdAndStatusIn(
            Long rideId,
            Long passengerProfileId,
            Collection<BookingStatus> statuses
    );

    @Query(
            value = """
                    SELECT b FROM Booking b
                    JOIN FETCH b.ride r
                    JOIN FETCH r.driverProfile d
                    JOIN FETCH d.user du
                    JOIN FETCH r.vehicle v
                    JOIN FETCH b.passengerProfile p
                    JOIN FETCH p.user pu
                    WHERE p.id = :passengerProfileId
                      AND (:status IS NULL OR b.status = :status)
                    """,
            countQuery = """
                    SELECT COUNT(b) FROM Booking b
                    WHERE b.passengerProfile.id = :passengerProfileId
                      AND (:status IS NULL OR b.status = :status)
                    """
    )
    Page<Booking> findPassengerBookingsFiltered(
            @Param("passengerProfileId") Long passengerProfileId,
            @Param("status") BookingStatus status,
            Pageable pageable
    );

    @Query(
            value = """
                    SELECT b FROM Booking b
                    JOIN FETCH b.ride r
                    JOIN FETCH b.passengerProfile p
                    JOIN FETCH p.user pu
                    WHERE r.id = :rideId
                      AND (:status IS NULL OR b.status = :status)
                    """,
            countQuery = """
                    SELECT COUNT(b) FROM Booking b
                    WHERE b.ride.id = :rideId
                      AND (:status IS NULL OR b.status = :status)
                    """
    )
    Page<Booking> findDriverRideBookingsFiltered(
            @Param("rideId") Long rideId,
            @Param("status") BookingStatus status,
            Pageable pageable
    );

    @Query(
            value = """
                    SELECT b FROM Booking b
                    JOIN FETCH b.ride r
                    JOIN FETCH r.driverProfile d
                    JOIN FETCH b.passengerProfile p
                    JOIN FETCH p.user pu
                    WHERE d.id = :driverProfileId
                      AND (:status IS NULL OR b.status = :status)
                    """,
            countQuery = """
                    SELECT COUNT(b) FROM Booking b
                    WHERE b.ride.driverProfile.id = :driverProfileId
                      AND (:status IS NULL OR b.status = :status)
                    """
    )
    Page<Booking> findAllDriverBookingsFiltered(
            @Param("driverProfileId") Long driverProfileId,
            @Param("status") BookingStatus status,
            Pageable pageable
    );

    @Query(
            value = """
                    SELECT b FROM Booking b
                    JOIN FETCH b.ride r
                    JOIN FETCH r.driverProfile d
                    JOIN FETCH d.user du
                    JOIN FETCH r.vehicle v
                    JOIN FETCH b.passengerProfile p
                    JOIN FETCH p.user pu
                    WHERE (:status IS NULL OR b.status = :status)
                      AND (:rideId IS NULL OR r.id = :rideId)
                    """,
            countQuery = """
                    SELECT COUNT(b) FROM Booking b
                    WHERE (:status IS NULL OR b.status = :status)
                      AND (:rideId IS NULL OR b.ride.id = :rideId)
                    """
    )
    Page<Booking> findAllAdminFiltered(
            @Param("status") BookingStatus status,
            @Param("rideId") Long rideId,
            Pageable pageable
    );

    @Query("""
            SELECT b FROM Booking b
            JOIN FETCH b.ride r
            WHERE b.status = :pendingStatus
              AND b.paymentExpiresAt <= :cutoff
            """)
    List<Booking> findExpiredPendingBookings(
            @Param("pendingStatus") BookingStatus pendingStatus,
            @Param("cutoff") Instant cutoff
    );

    @Query("""
            SELECT b FROM Booking b
            JOIN FETCH b.ride r
            JOIN FETCH b.passengerProfile pp
            JOIN FETCH pp.user pu
            WHERE r.id = :rideId
              AND b.status IN :statuses
            """)
    List<Booking> findAllByRideIdAndStatusInWithDetails(
            @Param("rideId") Long rideId,
            @Param("statuses") Collection<BookingStatus> statuses
    );

    @Query("""
            SELECT COALESCE(SUM(b.seatsBooked), 0) FROM Booking b
            WHERE b.ride.id = :rideId
              AND (b.status = com.ridemitra.backend.entity.enums.BookingStatus.CONFIRMED
                   OR (b.status = com.ridemitra.backend.entity.enums.BookingStatus.PENDING_PAYMENT
                       AND b.paymentExpiresAt > :cutoff))
            """)
    long countActiveReservedSeats(
            @Param("rideId") Long rideId,
            @Param("cutoff") Instant cutoff
    );

    long countByStatus(BookingStatus status);
}
