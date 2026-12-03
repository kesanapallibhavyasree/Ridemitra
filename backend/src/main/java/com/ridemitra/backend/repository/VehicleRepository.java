package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.Vehicle;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Vehicle} records.
 */
public interface VehicleRepository extends BaseRepository<Vehicle, Long> {

    Optional<Vehicle> findByDriverProfileId(Long driverProfileId);

    Optional<Vehicle> findByRegistrationNumber(String registrationNumber);

    boolean existsByDriverProfileId(Long driverProfileId);

    boolean existsByRegistrationNumber(String registrationNumber);

    List<Vehicle> findAllByDriverProfileIdIn(Collection<Long> driverProfileIds);

    @Query("""
            SELECT COUNT(v) FROM Vehicle v
            WHERE v.insuranceExpiryDate < :referenceDate
               OR v.pucExpiryDate < :referenceDate
               OR (v.fitnessExpiryDate IS NOT NULL AND v.fitnessExpiryDate < :referenceDate)
               OR (v.commercialPermitExpiryDate IS NOT NULL AND v.commercialPermitExpiryDate < :referenceDate)
            """)
    long countVehiclesWithExpiredDocuments(@Param("referenceDate") LocalDate referenceDate);
}
