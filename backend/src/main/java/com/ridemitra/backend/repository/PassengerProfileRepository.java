package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.PassengerProfile;

import java.util.Optional;

/**
 * Spring Data JPA repository for {@link PassengerProfile} records.
 */
public interface PassengerProfileRepository extends BaseRepository<PassengerProfile, Long> {

    Optional<PassengerProfile> findByUserId(Long userId);

    boolean existsByUserId(Long userId);
}
