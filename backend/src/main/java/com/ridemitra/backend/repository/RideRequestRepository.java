package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.RideRequest;
import com.ridemitra.backend.entity.enums.RideRequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link RideRequest} allocation & lifecycle queries.
 */
public interface RideRequestRepository extends BaseRepository<RideRequest, Long> {

    Optional<RideRequest> findByIdempotencyKey(String idempotencyKey);

    @Query("""
            SELECT rr FROM RideRequest rr
            JOIN FETCH rr.passengerProfile pp
            JOIN FETCH pp.user pu
            LEFT JOIN FETCH rr.assignedDriverProfile dp
            LEFT JOIN FETCH dp.user du
            LEFT JOIN FETCH rr.assignedVehicle av
            LEFT JOIN FETCH rr.assignedRide ar
            LEFT JOIN FETCH rr.convertedBooking cb
            WHERE rr.idempotencyKey = :idempotencyKey
            """)
    Optional<RideRequest> findByIdempotencyKeyWithDetails(@Param("idempotencyKey") String idempotencyKey);

    @Query("""
            SELECT rr FROM RideRequest rr
            JOIN FETCH rr.passengerProfile pp
            JOIN FETCH pp.user pu
            LEFT JOIN FETCH rr.assignedDriverProfile dp
            LEFT JOIN FETCH dp.user du
            LEFT JOIN FETCH rr.assignedVehicle av
            LEFT JOIN FETCH rr.assignedRide ar
            LEFT JOIN FETCH rr.convertedBooking cb
            WHERE rr.id = :requestId
            """)
    Optional<RideRequest> findByIdWithDetails(@Param("requestId") Long requestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT rr FROM RideRequest rr
            JOIN FETCH rr.passengerProfile pp
            JOIN FETCH pp.user pu
            LEFT JOIN FETCH rr.assignedDriverProfile dp
            LEFT JOIN FETCH dp.user du
            LEFT JOIN FETCH rr.assignedVehicle av
            LEFT JOIN FETCH rr.assignedRide ar
            LEFT JOIN FETCH rr.convertedBooking cb
            WHERE rr.id = :requestId
            """)
    Optional<RideRequest> findByIdForUpdate(@Param("requestId") Long requestId);

    @Query(
            value = """
                    SELECT rr FROM RideRequest rr
                    JOIN FETCH rr.passengerProfile pp
                    JOIN FETCH pp.user pu
                    LEFT JOIN FETCH rr.assignedDriverProfile dp
                    LEFT JOIN FETCH dp.user du
                    LEFT JOIN FETCH rr.assignedVehicle av
                    LEFT JOIN FETCH rr.assignedRide ar
                    LEFT JOIN FETCH rr.convertedBooking cb
                    WHERE pp.id = :passengerProfileId
                      AND (:status IS NULL OR rr.status = :status)
                    """,
            countQuery = """
                    SELECT COUNT(rr) FROM RideRequest rr
                    WHERE rr.passengerProfile.id = :passengerProfileId
                      AND (:status IS NULL OR rr.status = :status)
                    """
    )
    Page<RideRequest> findPassengerRequestsFiltered(
            @Param("passengerProfileId") Long passengerProfileId,
            @Param("status") RideRequestStatus status,
            Pageable pageable
    );

    @Query("""
            SELECT rr FROM RideRequest rr
            JOIN FETCH rr.passengerProfile pp
            JOIN FETCH pp.user pu
            WHERE rr.status = :status
              AND rr.advancePaid = true
              AND (rr.allocationExpiresAt IS NULL OR rr.allocationExpiresAt > :cutoff)
              AND rr.departureTime > :cutoff
            ORDER BY rr.departureTime ASC, rr.id ASC
            """)
    List<RideRequest> findAllOpenPaidRequests(
            @Param("status") RideRequestStatus status,
            @Param("cutoff") Instant cutoff
    );

    @Query("""
            SELECT rr FROM RideRequest rr
            JOIN FETCH rr.passengerProfile pp
            JOIN FETCH pp.user pu
            WHERE rr.status = :status
              AND rr.advancePaid = false
              AND rr.paymentExpiresAt <= :cutoff
            """)
    List<RideRequest> findExpiredUnpaidRequests(
            @Param("status") RideRequestStatus status,
            @Param("cutoff") Instant cutoff
    );

    @Query("""
            SELECT rr FROM RideRequest rr
            JOIN FETCH rr.passengerProfile pp
            JOIN FETCH pp.user pu
            WHERE rr.status = :status
              AND rr.advancePaid = true
              AND rr.allocationExpiresAt IS NOT NULL
              AND rr.allocationExpiresAt <= :cutoff
            """)
    List<RideRequest> findExpiredAllocationRequests(
            @Param("status") RideRequestStatus status,
            @Param("cutoff") Instant cutoff
    );
}
