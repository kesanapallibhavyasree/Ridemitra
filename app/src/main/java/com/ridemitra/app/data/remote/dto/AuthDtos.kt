package com.ridemitra.app.data.remote.dto

data class PassengerRegistrationRequest(
    val fullName: String,
    val email: String,
    val phoneNumber: String,
    val password: String
)

data class DriverRegistrationRequest(
    val fullName: String,
    val email: String,
    val phoneNumber: String,
    val password: String,
    val licenseNumber: String,
    val licenseExpiryDate: String
)

data class LoginRequest(
    val email: String,
    val password: String
)

data class RefreshTokenRequest(
    val refreshToken: String
)

data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String,
    val expiresInMs: Long,
    val user: UserSummaryDto
)

data class UserSummaryDto(
    val id: Long,
    val fullName: String,
    val email: String,
    val phoneNumber: String,
    val role: String,
    val status: String
)
