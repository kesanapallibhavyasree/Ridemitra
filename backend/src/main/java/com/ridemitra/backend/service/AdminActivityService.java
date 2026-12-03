package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.AdminActivityLogResponse;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.entity.AdminActivityLog;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.AdminActionType;
import com.ridemitra.backend.repository.AdminActivityLogRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service recording and querying immutable administrative audit logs.
 */
@Service
public class AdminActivityService {

    private final AdminActivityLogRepository adminActivityLogRepository;
    private final AdminIdentityResolver adminIdentityResolver;

    public AdminActivityService(
            AdminActivityLogRepository adminActivityLogRepository,
            AdminIdentityResolver adminIdentityResolver
    ) {
        this.adminActivityLogRepository = adminActivityLogRepository;
        this.adminIdentityResolver = adminIdentityResolver;
    }

    @Transactional
    public AdminActivityLog recordAction(
            User adminUser,
            AdminActionType action,
            String targetType,
            Long targetId,
            Long targetUserId,
            String previousState,
            String newState,
            String remarks
    ) {
        AdminActivityLog entry = new AdminActivityLog(
                adminUser,
                action,
                targetType,
                targetId,
                targetUserId,
                previousState,
                newState,
                remarks
        );
        return adminActivityLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AdminActivityLogResponse> getActivities(
            String adminEmail,
            AdminActionType action,
            Long adminUserId,
            Long targetUserId,
            int page,
            int size
    ) {
        adminIdentityResolver.resolveActiveAdmin(adminEmail);
        Pageable pageable = adminIdentityResolver.buildPageable(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );
        Page<AdminActivityLog> result = adminActivityLogRepository.findAllFiltered(
                action,
                adminUserId,
                targetUserId,
                pageable
        );
        return PagedResponse.from(result, AdminActivityLogResponse::from);
    }
}
