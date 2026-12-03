package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.AdminActionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Persistent audit trail recording administrative decisions on user accounts,
 * passenger identity verification, and driver compliance reviews.
 */
@Entity
@Table(name = "admin_activity_logs")
public class AdminActivityLog extends BaseEntity {

    @NotNull(message = "Admin user reference is required.")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "admin_user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_admin_activity_admin_user")
    )
    private User adminUser;

    @NotBlank(message = "Admin email snapshot is required.")
    @Size(max = 150)
    @Column(name = "admin_email", nullable = false, length = 150)
    private String adminEmail;

    @NotNull(message = "Admin action type is required.")
    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 40)
    private AdminActionType action;

    @NotBlank(message = "Target entity type is required.")
    @Size(max = 40)
    @Column(name = "target_type", nullable = false, length = 40)
    private String targetType;

    @NotNull(message = "Target record ID is required.")
    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "target_user_id")
    private Long targetUserId;

    @Size(max = 100)
    @Column(name = "previous_state", length = 100)
    private String previousState;

    @Size(max = 100)
    @Column(name = "new_state", length = 100)
    private String newState;

    @Size(max = 500)
    @Column(name = "remarks", length = 500)
    private String remarks;

    protected AdminActivityLog() {
        // Required by JPA
    }

    public AdminActivityLog(
            User adminUser,
            AdminActionType action,
            String targetType,
            Long targetId,
            Long targetUserId,
            String previousState,
            String newState,
            String remarks
    ) {
        this.adminUser = adminUser;
        this.adminEmail = adminUser != null ? adminUser.getEmail() : null;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.targetUserId = targetUserId;
        this.previousState = previousState;
        this.newState = newState;
        this.remarks = remarks;
    }

    public User getAdminUser() {
        return adminUser;
    }

    public String getAdminEmail() {
        return adminEmail;
    }

    public AdminActionType getAction() {
        return action;
    }

    public String getTargetType() {
        return targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public Long getTargetUserId() {
        return targetUserId;
    }

    public String getPreviousState() {
        return previousState;
    }

    public String getNewState() {
        return newState;
    }

    public String getRemarks() {
        return remarks;
    }
}
