package com.ridemitra.backend.entity.enums;

/**
 * Verification lifecycle for RideMitra commercial driver onboarding.
 * Drivers must never be automatically approved.
 */
public enum DriverVerificationStatus {
    NOT_SUBMITTED,
    UPLOADED,
    PENDING_REVIEW,
    APPROVED,
    REJECTED,
    EXPIRED,
    SUSPENDED
}
