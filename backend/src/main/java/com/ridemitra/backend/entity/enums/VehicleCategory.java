package com.ridemitra.backend.entity.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

/**
 * Commercial cab categories supported on the RideMitra platform.
 */
public enum VehicleCategory {
    SEDAN,
    SUV,
    EV,
    COMPACT;

    @JsonCreator
    public static VehicleCategory fromValue(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return VehicleCategory.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
