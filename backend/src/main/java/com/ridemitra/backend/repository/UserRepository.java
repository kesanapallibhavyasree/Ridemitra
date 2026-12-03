package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    long countByRole(UserRole role);

    long countByStatus(UserStatus status);

    long countByRoleAndStatus(UserRole role, UserStatus status);

    boolean existsByRoleAndStatus(UserRole role, UserStatus status);

    @Query("""
            SELECT u FROM User u
            WHERE (:role IS NULL OR u.role = :role)
              AND (:status IS NULL OR u.status = :status)
              AND (:hasSearch = false
                   OR LOWER(u.fullName) LIKE :searchPattern
                   OR LOWER(u.email) LIKE :searchPattern
                   OR u.phoneNumber LIKE :searchPattern)
            """)
    Page<User> findAllFiltered(
            @Param("role") UserRole role,
            @Param("status") UserStatus status,
            @Param("hasSearch") boolean hasSearch,
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );
}
