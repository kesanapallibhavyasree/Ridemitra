package com.ridemitra.backend.entity.enums;

/**
 * Platform user roles in RideMitra.
 * ADMIN accounts must never be created via public self-registration.
 */
public enum UserRole {
    PASSENGER,
    DRIVER,
    ADMIN;

    public boolean isPubliclyRegistrable() {
        return this == PASSENGER || this == DRIVER;
    }
}
