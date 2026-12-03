package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link DriverProfile} records.
 */
public interface DriverProfileRepository extends BaseRepository<DriverProfile, Long> {

    Optional<DriverProfile> findByUserId(Long userId);

    Optional<DriverProfile> findByLicenseNumber(String licenseNumber);

    boolean existsByUserId(Long userId);

    boolean existsByLicenseNumber(String licenseNumber);

    List<DriverProfile> findAllByVerificationStatus(DriverVerificationStatus verificationStatus);

    List<DriverProfile> findAllByVerificationStatusAndAvailableTrue(DriverVerificationStatus verificationStatus);

    long countByVerificationStatus(DriverVerificationStatus verificationStatus);

    long countByAvailableTrue();

    @Query("SELECT COALESCE(SUM(d.completedRidesCount), 0L) FROM DriverProfile d")
    long sumCompletedRides();

    @Query("SELECT COUNT(d) FROM DriverProfile d WHERE d.licenseExpiryDate IS NULL OR d.licenseExpiryDate < :referenceDate")
    long countDriversWithMissingOrExpiredLicense(@Param("referenceDate") LocalDate referenceDate);

    @Query("SELECT d FROM DriverProfile d JOIN FETCH d.user u WHERE d.id = :driverProfileId")
    Optional<DriverProfile> findByIdWithUser(@Param("driverProfileId") Long driverProfileId);

    @Query("SELECT d FROM DriverProfile d JOIN FETCH d.user u WHERE u.id = :userId")
    Optional<DriverProfile> findByUserIdWithUser(@Param("userId") Long userId);

    @Query(
            value = """
                    SELECT d FROM DriverProfile d
                    JOIN FETCH d.user u
                    WHERE d.verificationStatus IN :verificationStatuses
                      AND (:accountStatus IS NULL OR u.status = :accountStatus)
                      AND (:available IS NULL OR d.available = :available)
                      AND (:hasSearch = false
                           OR LOWER(u.fullName) LIKE :searchPattern
                           OR LOWER(u.email) LIKE :searchPattern
                           OR u.phoneNumber LIKE :searchPattern
                           OR LOWER(d.licenseNumber) LIKE :searchPattern)
                    """,
            countQuery = """
                    SELECT COUNT(d) FROM DriverProfile d
                    JOIN d.user u
                    WHERE d.verificationStatus IN :verificationStatuses
                      AND (:accountStatus IS NULL OR u.status = :accountStatus)
                      AND (:available IS NULL OR d.available = :available)
                      AND (:hasSearch = false
                           OR LOWER(u.fullName) LIKE :searchPattern
                           OR LOWER(u.email) LIKE :searchPattern
                           OR u.phoneNumber LIKE :searchPattern
                           OR LOWER(d.licenseNumber) LIKE :searchPattern)
                    """
    )
    Page<DriverProfile> findAllFiltered(
            @Param("verificationStatuses") Collection<DriverVerificationStatus> verificationStatuses,
            @Param("accountStatus") UserStatus accountStatus,
            @Param("available") Boolean available,
            @Param("hasSearch") boolean hasSearch,
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );
}
