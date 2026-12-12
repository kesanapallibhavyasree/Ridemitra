package com.ridemitra.app.data.remote.dto

data class PassengerProfileResponse(
    val userId: Long,
    val profileId: Long,
    val fullName: String,
    val email: String,
    val phoneNumber: String,
    val role: String,
    val status: String,
    val preferredAirportCode: String? = null,
    val emergencyContactName: String? = null,
    val emergencyContactPhone: String? = null,
    val identityVerified: Boolean = false,
    val averageRating: Double = 5.0,
    val completedRidesCount: Int = 0,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class UpdatePassengerProfileRequest(
    val fullName: String? = null,
    val phoneNumber: String? = null,
    val preferredAirportCode: String? = null,
    val emergencyContactName: String? = null,
    val emergencyContactPhone: String? = null
)

data class PassengerRideSearchResponse(
    val rideId: Long,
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
    val availableLuggageBags: Int,
    val farePerPassenger: Double,
    val status: String,
    val rideNotes: String? = null,
    val driverName: String,
    val driverAverageRating: Double? = null,
    val driverCompletedRidesCount: Int = 0,
    val vehicleManufacturer: String,
    val vehicleModel: String,
    val vehicleCategory: String,
    val vehicleRegistrationNumber: String,
    val allowedRideMitraCapacity: Int
)

data class RideMatchRequest(
    val sourceAirportCode: String,
    val preferredTerminal: String? = null,
    val preferredPillar: String? = null,
    val pickupLatitude: Double? = null,
    val pickupLongitude: Double? = null,
    val destinationName: String,
    val destinationLocality: String? = null,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null,
    val preferredDepartureTime: String,
    val maxEarlyMinutes: Int? = 20,
    val maxWaitingMinutes: Int? = 60,
    val maxStraightLineDistanceKm: Double? = 15.0,
    val requestedSeats: Int,
    val requiredLuggageBags: Int,
    val rideOptionType: String? = "SHARED_POOL",
    val preferredVehicleCategory: String? = null,
    val strictVehicleCategory: Boolean? = false,
    val maxFarePerPassenger: Double? = null,
    val includeAlternatives: Boolean? = true,
    val limit: Int? = 15
)

data class RideMatchScoreBreakdown(
    val destinationScore: Double = 0.0,
    val timeScore: Double = 0.0,
    val pickupScore: Double = 0.0,
    val fareScore: Double = 0.0,
    val capacityScore: Double = 0.0,
    val preferenceAndRatingScore: Double = 0.0,
    val seatScore: Double = 0.0,
    val luggageScore: Double = 0.0,
    val driverRatingScore: Double = 0.0
)

data class RideMatchItemResponse(
    val ride: PassengerRideSearchResponse,
    val rideVersion: Long = 0L,
    val matchScore: Double = 0.0,
    val matchQuality: String = "GOOD",
    val qualityLabel: String? = null,
    val destinationDistanceKm: Double? = null,
    val pickupDistanceKm: Double? = null,
    val departureDeltaMinutes: Long = 0L,
    val matchReasons: List<String> = emptyList(),
    val scoreBreakdown: RideMatchScoreBreakdown? = null
)

data class RideMatchResponse(
    val exactMatchCount: Int = 0,
    val alternativeCount: Int = 0,
    val matches: List<RideMatchItemResponse> = emptyList(),
    val alternatives: List<RideMatchItemResponse> = emptyList(),
    val summaryMessage: String? = null,
    val noMatchReasons: List<String> = emptyList()
)

data class CreateBookingRequest(
    val rideId: Long,
    val requestedSeats: Int,
    val luggageBagsBooked: Int,
    val rideOptionType: String,
    val idempotencyKey: String
)

data class CancelBookingRequest(
    val reason: String
)

data class BookingResponse(
    val bookingId: Long,
    val bookingReference: String,
    val rideId: Long,
    val passengerProfileId: Long,
    val passengerName: String,
    val rideOptionType: String,
    val requestedSeats: Int,
    val seatsBooked: Int,
    val luggageBagsBooked: Int,
    val unitFare: Double,
    val originalAmount: Double,
    val discountCode: String? = null,
    val discountPercent: Double = 0.0,
    val discountAmount: Double = 0.0,
    val finalAmount: Double,
    val advanceAmount: Double,
    val remainingAmount: Double,
    val paidAmount: Double = 0.0,
    val status: String,
    val paymentExpiresAt: String,
    val confirmedAt: String? = null,
    val cancelledAt: String? = null,
    val cancellationReason: String? = null,
    val sourceAirportCode: String,
    val pickupTerminal: String,
    val pickupPillar: String? = null,
    val destinationName: String,
    val destinationLocality: String,
    val departureTime: String,
    val driverName: String,
    val vehicleRegistrationNumber: String,
    val vehicleCategory: String,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class InitiatePaymentRequest(
    val bookingId: Long,
    val paymentType: String,
    val idempotencyKey: String
)

data class VerifyPaymentRequest(
    val transactionReference: String,
    val gatewayOrderId: String,
    val gatewayPaymentId: String,
    val gatewaySignature: String
)

data class PaymentResponse(
    val paymentId: Long,
    val transactionReference: String,
    val bookingId: Long? = null,
    val rideRequestId: Long? = null,
    val bookingReference: String,
    val paymentType: String,
    val gatewayProvider: String,
    val gatewayOrderId: String? = null,
    val gatewayPaymentId: String? = null,
    val amount: Double,
    val currency: String = "INR",
    val status: String,
    val failureReason: String? = null,
    val paidAt: String? = null,
    val createdAt: String? = null
)

data class RefundResponse(
    val refundId: Long,
    val refundReference: String,
    val bookingId: Long? = null,
    val rideRequestId: Long? = null,
    val bookingReference: String,
    val paymentId: Long? = null,
    val refundAmount: Double,
    val refundPercentage: Double,
    val status: String,
    val gatewayRefundId: String? = null,
    val reason: String? = null,
    val failureReason: String? = null,
    val retryCount: Int = 0,
    val processedAt: String? = null,
    val createdAt: String? = null
)

data class BookingCancellationResponse(
    val booking: BookingResponse,
    val refund: RefundResponse,
    val message: String
)

data class CreateRideRequestPayload(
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
    val rideOptionType: String,
    val requestedSeats: Int,
    val sharingPassengerCount: Int? = null,
    val requiredLuggageBags: Int,
    val idempotencyKey: String,
    val notes: String? = null
)

data class InitiateRideRequestPaymentPayload(
    val idempotencyKey: String
)

data class RideRequestResponse(
    val rideRequestId: Long,
    val requestReference: String,
    val passengerProfileId: Long,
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
    val unitFare: Double,
    val originalAmount: Double,
    val discountCode: String? = null,
    val discountPercent: Double = 0.0,
    val discountAmount: Double = 0.0,
    val finalAmount: Double,
    val advanceAmount: Double,
    val remainingAmount: Double,
    val paidAmount: Double = 0.0,
    val advancePaid: Boolean = false,
    val status: String,
    val paymentExpiresAt: String,
    val allocationExpiresAt: String? = null,
    val advancePaidAt: String? = null,
    val assignedDriverName: String? = null,
    val assignedDriverRating: Double? = null,
    val assignedDriverPhone: String? = null,
    val assignedVehicleModel: String? = null,
    val assignedVehicleRegistration: String? = null,
    val assignedVehicleCategory: String? = null,
    val assignedRideId: Long? = null,
    val convertedBookingId: Long? = null,
    val convertedBookingReference: String? = null,
    val assignedAt: String? = null,
    val cancelledAt: String? = null,
    val cancellationReason: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class RideRequestCancellationResponse(
    val rideRequest: RideRequestResponse,
    val refund: RefundResponse,
    val message: String
)
