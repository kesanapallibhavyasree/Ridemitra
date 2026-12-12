package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Ride} records and passenger ride discovery queries.
 */
public interface RideRepository extends BaseRepository<Ride, Long> {

    @Query("""
            SELECT r FROM Ride r
            JOIN FETCH r.driverProfile d
            JOIN FETCH d.user u
            JOIN FETCH r.vehicle v
            WHERE r.id = :rideId AND d.id = :driverProfileId
            """)
    Optional<Ride> findByIdAndDriverProfileId(
            @Param("rideId") Long rideId,
            @Param("driverProfileId") Long driverProfileId
    );

    @Query("""
            SELECT r FROM Ride r
            JOIN FETCH r.driverProfile d
            JOIN FETCH d.user u
            JOIN FETCH r.vehicle v
            WHERE r.id = :rideId
            """)
    Optional<Ride> findByIdWithDetails(@Param("rideId") Long rideId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT r FROM Ride r
            JOIN FETCH r.driverProfile d
            JOIN FETCH d.user u
            JOIN FETCH r.vehicle v
            WHERE r.id = :rideId
            """)
    Optional<Ride> findByIdForUpdate(@Param("rideId") Long rideId);

    @Query(
            value = """
                    SELECT r FROM Ride r
                    JOIN FETCH r.driverProfile d
                    JOIN FETCH d.user u
                    JOIN FETCH r.vehicle v
                    WHERE d.id = :driverProfileId
                      AND (:status IS NULL OR r.status = :status)
                      AND (:fromTime IS NULL OR r.departureTime >= :fromTime)
                      AND (:toTime IS NULL OR r.departureTime <= :toTime)
                    """,
            countQuery = """
                    SELECT COUNT(r) FROM Ride r
                    WHERE r.driverProfile.id = :driverProfileId
                      AND (:status IS NULL OR r.status = :status)
                      AND (:fromTime IS NULL OR r.departureTime >= :fromTime)
                      AND (:toTime IS NULL OR r.departureTime <= :toTime)
                    """
    )
    Page<Ride> findDriverRidesFiltered(
            @Param("driverProfileId") Long driverProfileId,
            @Param("status") RideStatus status,
            @Param("fromTime") Instant fromTime,
            @Param("toTime") Instant toTime,
            Pageable pageable
    );

    @Query(
            value = """
                    SELECT r FROM Ride r
                    JOIN FETCH r.driverProfile d
                    JOIN FETCH d.user u
                    JOIN FETCH r.vehicle v
                    WHERE r.status = :requiredStatus
                      AND r.availableSeats >= :minSeats
                      AND r.departureTime >= :departureFrom
                      AND (:departureTo IS NULL OR r.departureTime <= :departureTo)
                      AND u.status = :activeUserStatus
                      AND d.verificationStatus = :approvedDriverStatus
                      AND d.licenseExpiryDate IS NOT NULL
                      AND d.licenseExpiryDate >= :referenceDate
                      AND v.insuranceExpiryDate >= :referenceDate
                      AND v.pucExpiryDate >= :referenceDate
                      AND (v.fitnessExpiryDate IS NULL OR v.fitnessExpiryDate >= :referenceDate)
                      AND (v.commercialPermitExpiryDate IS NULL OR v.commercialPermitExpiryDate >= :referenceDate)
                      AND (:hasAirport = false OR r.sourceAirportCode = :airportCode)
                      AND (:hasDestination = false
                           OR LOWER(r.destinationName) LIKE :destinationPattern
                           OR LOWER(r.destinationLocality) LIKE :destinationPattern)
                      AND (:vehicleCategory IS NULL OR v.vehicleCategory = :vehicleCategory)
                      AND (:maxFare IS NULL OR r.farePerPassenger <= :maxFare)
                    """,
            countQuery = """
                    SELECT COUNT(r) FROM Ride r
                    JOIN r.driverProfile d
                    JOIN d.user u
                    JOIN r.vehicle v
                    WHERE r.status = :requiredStatus
                      AND r.availableSeats >= :minSeats
                      AND r.departureTime >= :departureFrom
                      AND (:departureTo IS NULL OR r.departureTime <= :departureTo)
                      AND u.status = :activeUserStatus
                      AND d.verificationStatus = :approvedDriverStatus
                      AND d.licenseExpiryDate IS NOT NULL
                      AND d.licenseExpiryDate >= :referenceDate
                      AND v.insuranceExpiryDate >= :referenceDate
                      AND v.pucExpiryDate >= :referenceDate
                      AND (v.fitnessExpiryDate IS NULL OR v.fitnessExpiryDate >= :referenceDate)
                      AND (v.commercialPermitExpiryDate IS NULL OR v.commercialPermitExpiryDate >= :referenceDate)
                      AND (:hasAirport = false OR r.sourceAirportCode = :airportCode)
                      AND (:hasDestination = false
                           OR LOWER(r.destinationName) LIKE :destinationPattern
                           OR LOWER(r.destinationLocality) LIKE :destinationPattern)
                      AND (:vehicleCategory IS NULL OR v.vehicleCategory = :vehicleCategory)
                      AND (:maxFare IS NULL OR r.farePerPassenger <= :maxFare)
                    """
    )
    Page<Ride> searchEligibleRides(
            @Param("requiredStatus") RideStatus requiredStatus,
            @Param("minSeats") int minSeats,
            @Param("departureFrom") Instant departureFrom,
            @Param("departureTo") Instant departureTo,
            @Param("activeUserStatus") UserStatus activeUserStatus,
            @Param("approvedDriverStatus") DriverVerificationStatus approvedDriverStatus,
            @Param("referenceDate") LocalDate referenceDate,
            @Param("hasAirport") boolean hasAirport,
            @Param("airportCode") String airportCode,
            @Param("hasDestination") boolean hasDestination,
            @Param("destinationPattern") String destinationPattern,
            @Param("vehicleCategory") VehicleCategory vehicleCategory,
            @Param("maxFare") BigDecimal maxFare,
            Pageable pageable
    );

    @Query("""
            SELECT r FROM Ride r
            JOIN FETCH r.driverProfile d
            JOIN FETCH d.user u
            JOIN FETCH r.vehicle v
            WHERE r.status = :requiredStatus
            ORDER BY r.departureTime ASC, r.id ASC
            """)
    List<Ride> findAllByStatusWithDetails(@Param("requiredStatus") RideStatus requiredStatus);

    @Query("""
            SELECT r FROM Ride r
            JOIN FETCH r.driverProfile d
            JOIN FETCH d.user u
            JOIN FETCH r.vehicle v
            WHERE r.status = :requiredStatus
              AND r.sourceAirportCode = :airportCode
              AND r.availableSeats >= :minSeats
              AND r.availableLuggageBags >= :minLuggageBags
              AND r.departureTime >= :departureFrom
              AND r.departureTime <= :departureTo
              AND u.status = :activeUserStatus
              AND d.verificationStatus = :approvedDriverStatus
              AND d.licenseExpiryDate IS NOT NULL
              AND d.licenseExpiryDate >= :referenceDate
              AND v.insuranceExpiryDate >= :referenceDate
              AND v.pucExpiryDate >= :referenceDate
              AND (v.fitnessExpiryDate IS NULL OR v.fitnessExpiryDate >= :referenceDate)
              AND (v.commercialPermitExpiryDate IS NULL OR v.commercialPermitExpiryDate >= :referenceDate)
            ORDER BY r.departureTime ASC, r.id ASC
            """)
    List<Ride> findMatchCandidates(
            @Param("requiredStatus") RideStatus requiredStatus,
            @Param("airportCode") String airportCode,
            @Param("minSeats") int minSeats,
            @Param("minLuggageBags") int minLuggageBags,
            @Param("departureFrom") Instant departureFrom,
            @Param("departureTo") Instant departureTo,
            @Param("activeUserStatus") UserStatus activeUserStatus,
            @Param("approvedDriverStatus") DriverVerificationStatus approvedDriverStatus,
            @Param("referenceDate") LocalDate referenceDate
    );

    @Query("""
            SELECT r FROM Ride r
            JOIN FETCH r.driverProfile d
            JOIN FETCH d.user u
            JOIN FETCH r.vehicle v
            WHERE d.id = :driverProfileId
              AND r.status IN :statuses
            ORDER BY r.departureTime ASC
            """)
    List<Ride> findAllByDriverProfileIdAndStatusIn(
            @Param("driverProfileId") Long driverProfileId,
            @Param("statuses") Collection<RideStatus> statuses
    );
}
