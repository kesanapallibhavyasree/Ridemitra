package com.ridemitra.backend.dto;

/**
 * Tier classifying how closely a scheduled ride satisfies a passenger's matching criteria.
 */
public enum MatchQuality {
    EXACT,
    HIGH,
    GOOD,
    ALTERNATIVE
}
