package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.enums.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Spring Data JPA repository for {@link PassengerProfile} records.
 */
public interface PassengerProfileRepository extends BaseRepository<PassengerProfile, Long> {

    Optional<PassengerProfile> findByUserId(Long userId);

    boolean existsByUserId(Long userId);

    long countByIdentityVerifiedTrue();

    @Query("SELECT COALESCE(SUM(p.completedRidesCount), 0L) FROM PassengerProfile p")
    long sumCompletedRides();

    @Query("SELECT p FROM PassengerProfile p JOIN FETCH p.user u WHERE u.id = :userId")
    Optional<PassengerProfile> findByUserIdWithUser(@Param("userId") Long userId);

    @Query(
            value = """
                    SELECT p FROM PassengerProfile p
                    JOIN FETCH p.user u
                    WHERE (:accountStatus IS NULL OR u.status = :accountStatus)
                      AND (:identityVerified IS NULL OR p.identityVerified = :identityVerified)
                      AND (:hasSearch = false
                           OR LOWER(u.fullName) LIKE :searchPattern
                           OR LOWER(u.email) LIKE :searchPattern
                           OR u.phoneNumber LIKE :searchPattern)
                    """,
            countQuery = """
                    SELECT COUNT(p) FROM PassengerProfile p
                    JOIN p.user u
                    WHERE (:accountStatus IS NULL OR u.status = :accountStatus)
                      AND (:identityVerified IS NULL OR p.identityVerified = :identityVerified)
                      AND (:hasSearch = false
                           OR LOWER(u.fullName) LIKE :searchPattern
                           OR LOWER(u.email) LIKE :searchPattern
                           OR u.phoneNumber LIKE :searchPattern)
                    """
    )
    Page<PassengerProfile> findAllFiltered(
            @Param("accountStatus") UserStatus accountStatus,
            @Param("identityVerified") Boolean identityVerified,
            @Param("hasSearch") boolean hasSearch,
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );
}
