package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.AdminActivityLog;
import com.ridemitra.backend.entity.enums.AdminActionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link AdminActivityLog} audit trail records.
 */
public interface AdminActivityLogRepository extends BaseRepository<AdminActivityLog, Long> {

    @EntityGraph(attributePaths = "adminUser")
    @Query("""
            SELECT a FROM AdminActivityLog a
            WHERE (:action IS NULL OR a.action = :action)
              AND (:adminUserId IS NULL OR a.adminUser.id = :adminUserId)
              AND (:targetUserId IS NULL OR a.targetUserId = :targetUserId)
            """)
    Page<AdminActivityLog> findAllFiltered(
            @Param("action") AdminActionType action,
            @Param("adminUserId") Long adminUserId,
            @Param("targetUserId") Long targetUserId,
            Pageable pageable
    );
}
