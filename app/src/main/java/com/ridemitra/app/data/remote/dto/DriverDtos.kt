package com.ridemitra.app.data.remote.dto

data class DriverProfileResponse(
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
    val verificationStatus: String,
    val available: Boolean = false,
    val eligibleForBookings: Boolean = false,
    val averageRating: Double = 5.0,
    val completedRidesCount: Int = 0,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class UpdateDriverProfileRequest(
    val fullName: String? = null,
    val phoneNumber: String? = null,
    val dateOfBirth: String? = null,
    val residentialAddress: String? = null,
    val emergencyContactName: String? = null,
    val emergencyContactPhone: String? = null,
    val panNumber: String? = null
)

data class DriverAvailabilityRequest(
    val available: Boolean
)

data class DriverLicenseRequest(
    val licenseNumber: String,
    val licenseCategory: String,
    val licenseIssueDate: String? = null,
    val licenseExpiryDate: String,
    val licenseFrontDocumentUrl: String? = null,
    val licenseBackDocumentUrl: String? = null
)

data class DriverLicenseResponse(
    val driverProfileId: Long,
    val licenseNumber: String? = null,
    val licenseCategory: String? = null,
    val licenseIssueDate: String? = null,
    val licenseExpiryDate: String? = null,
    val licenseFrontDocumentUrl: String? = null,
    val licenseBackDocumentUrl: String? = null,
    val expired: Boolean = false,
    val verificationStatus: String
)

data class VehicleRequest(
    val registrationNumber: String,
    val manufacturer: String,
    val model: String,
    val manufacturingYear: Int,
    val vehicleCategory: String,
    val passengerCapacityExclDriver: Int,
    val luggageCapacityBags: Int,
    val vehicleFrontImageUrl: String? = null,
    val vehicleRearImageUrl: String? = null,
    val rcNumber: String,
    val rcDocumentUrl: String? = null,
    val insurancePolicyNumber: String,
    val insuranceExpiryDate: String,
    val insuranceDocumentUrl: String? = null,
    val pucExpiryDate: String,
    val pucDocumentUrl: String? = null,
    val fitnessExpiryDate: String? = null,
    val fitnessDocumentUrl: String? = null,
    val commercialPermitExpiryDate: String? = null,
    val commercialPermitDocumentUrl: String? = null
)

data class VehicleResponse(
    val vehicleId: Long,
    val driverProfileId: Long,
    val registrationNumber: String,
    val manufacturer: String,
    val model: String,
    val manufacturingYear: Int,
    val vehicleCategory: String,
    val passengerCapacityExclDriver: Int,
    val allowedRideMitraCapacity: Int,
    val luggageCapacityBags: Int,
    val vehicleFrontImageUrl: String? = null,
    val vehicleRearImageUrl: String? = null,
    val rcNumber: String,
    val rcDocumentUrl: String? = null,
    val insurancePolicyNumber: String,
    val insuranceExpiryDate: String,
    val insuranceDocumentUrl: String? = null,
    val pucExpiryDate: String,
    val pucDocumentUrl: String? = null,
    val fitnessExpiryDate: String? = null,
    val fitnessDocumentUrl: String? = null,
    val commercialPermitExpiryDate: String? = null,
    val commercialPermitDocumentUrl: String? = null,
    val hasExpiredDocuments: Boolean = false,
    val expiredDocuments: List<String> = emptyList(),
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class DriverVerificationStatusResponse(
    val driverProfileId: Long,
    val accountStatus: String,
    val verificationStatus: String,
    val available: Boolean = false,
    val eligibleForDispatch: Boolean = false,
    val canAcceptRides: Boolean = false,
    val licenseExpired: Boolean = false,
    val vehicleRegistered: Boolean = false,
    val expiredDocuments: List<String> = emptyList(),
    val missingRequirements: List<String> = emptyList(),
    val verificationRemarks: String? = null,
    val verifiedAt: String? = null
)

data class CreateRideRequest(
    val sourceAirportCode: String,
    val sourceAirportName: String? = null,
    val pickupTerminal: String,
    val pickupPillar: String? = null,
    val destinationName: String,
    val destinationLocality: String,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null,
    val estimatedDistanceKm: Double? = null,
    val estimatedDurationMinutes: Int? = null,
    val departureTime: String,
    val totalOfferedSeats: Int,
    val availableLuggageBags: Int,
    val farePerPassenger: Double,
    val rideNotes: String? = null
)

data class UpdateRideStatusRequest(
    val status: String
)

data class UpdateRideSeatsRequest(
    val totalOfferedSeats: Int
)

data class CancelRideRequest(
    val reason: String
)

data class DriverRideResponse(
    val rideId: Long,
    val driverProfileId: Long,
    val vehicleId: Long,
    val vehicleRegistrationNumber: String,
    val vehicleManufacturer: String,
    val vehicleModel: String,
    val vehicleCategory: String,
    val vehicleAllowedRideMitraCapacity: Int,
    val vehicleMaxLuggageCapacityBags: Int,
    val sourceAirportCode: String,
    val sourceAirportName: String? = null,
    val pickupTerminal: String,
    val pickupPillar: String? = null,
    val destinationName: String,
    val destinationLocality: String,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null,
    val estimatedDistanceKm: Double? = null,
    val estimatedDurationMinutes: Int? = null,
    val departureTime: String,
    val totalOfferedSeats: Int,
    val availableSeats: Int,
    val reservedSeats: Int,
    val availableLuggageBags: Int,
    val farePerPassenger: Double,
    val status: String,
    val rideNotes: String? = null,
    val cancellationReason: String? = null,
    val startedAt: String? = null,
    val completedAt: String? = null,
    val cancelledAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class DriverBookingSummaryResponse(
    val bookingId: Long,
    val bookingReference: String,
    val rideId: Long,
    val sourceAirportCode: String = "",
    val pickupTerminal: String = "",
    val pickupPillar: String? = null,
    val destinationName: String = "",
    val destinationLocality: String = "",
    val departureTime: String = "",
    val passengerName: String,
    val passengerPhone: String? = null,
    val rideOptionType: String,
    val requestedSeats: Int,
    val seatsBooked: Int,
    val luggageBagsBooked: Int,
    val finalAmount: Double,
    val advanceAmount: Double = 0.0,
    val paidAmount: Double,
    val remainingAmount: Double = 0.0,
    val status: String,
    val paymentExpiresAt: String? = null,
    val confirmedAt: String? = null,
    val cancelledAt: String? = null,
    val cancellationReason: String? = null,
    val createdAt: String? = null
)

data class RejectRideRequestPayload(
    val reason: String? = null
)

data class DriverAvailableRequestResponse(
    val rideRequestId: Long,
    val requestReference: String,
    val passengerName: String,
    val sourceAirportCode: String,
    val sourceAirportName: String? = null,
    val pickupTerminal: String,
    val pickupPillar: String? = null,
    val destinationName: String,
    val destinationLocality: String,
    val estimatedDistanceKm: Double? = null,
    val estimatedDurationMinutes: Int? = null,
    val departureTime: String,
    val rideOptionType: String,
    val requestedSeats: Int,
    val sharingPassengerCount: Int = 1,
    val requiredLuggageBags: Int,
    val estimatedTotalFare: Double,
    val advanceAmount: Double,
    val remainingAmount: Double,
    val driverEstimatedPayout: Double,
    val status: String,
    val advancePaid: Boolean = false,
    val allocationExpiresAt: String? = null,
    val matchScore: Double = 0.0,
    val matchQualityLabel: String? = null,
    val matchReasons: List<String> = emptyList(),
    val createdAt: String? = null
)
