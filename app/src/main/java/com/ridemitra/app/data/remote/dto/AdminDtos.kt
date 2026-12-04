package com.ridemitra.app.data.remote.dto

data class AdminUserResponse(
    val userId: Long,
    val fullName: String,
    val email: String,
    val phoneNumber: String,
    val role: String,
    val status: String,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class AdminDashboardStatsResponse(
    val totalUsers: Long = 0L,
    val totalPassengers: Long = 0L,
    val totalDrivers: Long = 0L,
    val totalAdmins: Long = 0L,
    val activeUsers: Long = 0L,
    val pendingUsers: Long = 0L,
    val inactiveUsers: Long = 0L,
    val blockedUsers: Long = 0L,
    val verifiedPassengers: Long = 0L,
    val pendingVerificationDrivers: Long = 0L,
    val uploadedVerificationDrivers: Long = 0L,
    val approvedDrivers: Long = 0L,
    val rejectedDrivers: Long = 0L,
    val suspendedDrivers: Long = 0L,
    val expiredDrivers: Long = 0L,
    val onlineDrivers: Long = 0L,
    val registeredVehicles: Long = 0L,
    val driversWithExpiredOrMissingLicense: Long = 0L,
    val vehiclesWithExpiredDocuments: Long = 0L,
    val totalCompletedPassengerRides: Long = 0L,
    val totalCompletedDriverRides: Long = 0L,
    val bookingsSupported: Boolean = true,
    val paymentsSupported: Boolean = true,
    val moduleNotice: String? = null
)

data class AdminDriverSummaryResponse(
    val userId: Long,
    val driverProfileId: Long,
    val fullName: String,
    val email: String,
    val phoneNumber: String,
    val accountStatus: String,
    val verificationStatus: String,
    val available: Boolean = false,
    val eligibleForDispatch: Boolean = false,
    val canAcceptRides: Boolean = false,
    val licenseNumber: String? = null,
    val licenseExpiryDate: String? = null,
    val licenseExpired: Boolean = false,
    val panNumberMasked: String? = null,
    val vehicleRegistered: Boolean = false,
    val vehicleRegistrationNumber: String? = null,
    val vehicleModelSummary: String? = null,
    val hasExpiredVehicleDocuments: Boolean = false,
    val averageRating: Double = 5.0,
    val completedRidesCount: Int = 0,
    val verificationRemarks: String? = null,
    val verifiedAt: String? = null,
    val reviewedByAdminId: Long? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class AdminDriverDetailResponse(
    val userId: Long,
    val driverProfileId: Long,
    val fullName: String,
    val email: String,
    val phoneNumber: String,
    val role: String,
    val accountStatus: String,
    val dateOfBirth: String? = null,
    val residentialAddress: String? = null,
    val emergencyContactName: String? = null,
    val emergencyContactPhone: String? = null,
    val panNumberMasked: String? = null,
    val averageRating: Double = 5.0,
    val completedRidesCount: Int = 0,
    val reviewedByAdminId: Long? = null,
    val verification: DriverVerificationStatusResponse,
    val license: DriverLicenseResponse? = null,
    val vehicle: VehicleResponse? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class AdminPassengerResponse(
    val userId: Long,
    val passengerProfileId: Long,
    val fullName: String,
    val email: String,
    val phoneNumber: String,
    val accountStatus: String,
    val preferredAirportCode: String? = null,
    val emergencyContactName: String? = null,
    val emergencyContactPhone: String? = null,
    val identityVerified: Boolean = false,
    val averageRating: Double = 5.0,
    val completedRidesCount: Int = 0,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class AdminApprovalRequest(
    val remarks: String? = null
)

data class AdminReasonRequest(
    val reason: String
)

data class PassengerIdentityVerificationRequest(
    val verified: Boolean,
    val remarks: String? = null
)

data class AdminActivityLogResponse(
    val id: Long,
    val adminUserId: Long,
    val adminEmail: String,
    val action: String,
    val targetType: String,
    val targetId: Long? = null,
    val targetUserId: Long? = null,
    val previousState: String? = null,
    val newState: String? = null,
    val remarks: String? = null,
    val createdAt: String? = null
)
