package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.RefreshToken;
import com.ridemitra.backend.entity.User;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link RefreshToken} entities.
 */
public interface RefreshTokenRepository extends BaseRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("UPDATE RefreshToken r SET r.revoked = true, r.revokedAt = :revokedAt WHERE r.user = :user AND r.revoked = false")
    void revokeAllByUser(@Param("user") User user, @Param("revokedAt") Instant revokedAt);

    default void revokeAllByUser(User user) {
        revokeAllByUser(user, Instant.now());
    }
}
