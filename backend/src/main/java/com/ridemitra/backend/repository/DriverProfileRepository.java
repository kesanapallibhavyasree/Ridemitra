package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;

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
}
