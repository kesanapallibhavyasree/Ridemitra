package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link User} accounts.
 */
public interface UserRepository extends BaseRepository<User, Long> {

    Optional<User> findByEmail(String email);

    Optional<User> findByPhoneNumber(String phoneNumber);

    boolean existsByEmail(String email);

    boolean existsByPhoneNumber(String phoneNumber);

    List<User> findAllByRole(UserRole role);

    List<User> findAllByStatus(UserStatus status);
}
