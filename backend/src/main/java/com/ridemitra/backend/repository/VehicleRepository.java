package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.Vehicle;

import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Vehicle} records.
 */
public interface VehicleRepository extends BaseRepository<Vehicle, Long> {

    Optional<Vehicle> findByDriverProfileId(Long driverProfileId);

    Optional<Vehicle> findByRegistrationNumber(String registrationNumber);

    boolean existsByDriverProfileId(Long driverProfileId);

    boolean existsByRegistrationNumber(String registrationNumber);
}
