package com.ridemitra.backend.dto;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresInMs,
        UserSummaryResponse user
) {
    public AuthResponse(String accessToken, String refreshToken, long expiresInMs, UserSummaryResponse user) {
        this(accessToken, refreshToken, "Bearer", expiresInMs, user);
    }
}
