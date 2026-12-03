package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.AdminActivityLog;
import com.ridemitra.backend.entity.enums.AdminActionType;

import java.time.Instant;

/**
 * Read-only audit trail response DTO for Admin actions.
 */
public record AdminActivityLogResponse(
        Long id,
        Long adminUserId,
        String adminEmail,
        AdminActionType action,
        String targetType,
        Long targetId,
        Long targetUserId,
        String previousState,
        String newState,
        String remarks,
        Instant createdAt
) {
    public static AdminActivityLogResponse from(AdminActivityLog log) {
        return new AdminActivityLogResponse(
                log.getId(),
                log.getAdminUser() != null ? log.getAdminUser().getId() : null,
                log.getAdminEmail(),
                log.getAction(),
                log.getTargetType(),
                log.getTargetId(),
                log.getTargetUserId(),
                log.getPreviousState(),
                log.getNewState(),
                log.getRemarks(),
                log.getCreatedAt()
        );
    }
}
