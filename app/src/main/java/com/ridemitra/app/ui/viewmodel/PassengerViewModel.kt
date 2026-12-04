package com.ridemitra.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ridemitra.app.data.remote.ApiResult
import com.ridemitra.app.data.remote.NetworkModule
import com.ridemitra.app.data.remote.SandboxPaymentHelper
import com.ridemitra.app.data.remote.api.PassengerApi
import com.ridemitra.app.data.remote.dto.BookingCancellationResponse
import com.ridemitra.app.data.remote.dto.BookingResponse
import com.ridemitra.app.data.remote.dto.CancelBookingRequest
import com.ridemitra.app.data.remote.dto.CreateBookingRequest
import com.ridemitra.app.data.remote.dto.InitiatePaymentRequest
import com.ridemitra.app.data.remote.dto.PassengerProfileResponse
import com.ridemitra.app.data.remote.dto.PaymentResponse
import com.ridemitra.app.data.remote.dto.RefundResponse
import com.ridemitra.app.data.remote.dto.RideMatchItemResponse
import com.ridemitra.app.data.remote.dto.RideMatchRequest
import com.ridemitra.app.data.remote.dto.RideMatchResponse
import com.ridemitra.app.data.remote.dto.UpdatePassengerProfileRequest
import com.ridemitra.app.data.remote.dto.VerifyPaymentRequest
import com.ridemitra.app.data.remote.safeApiCall
import com.ridemitra.app.domain.model.Airport
import com.ridemitra.app.domain.model.BookingStatus
import com.ridemitra.app.domain.model.Destination
import com.ridemitra.app.domain.model.DriverVehicleInfo
import com.ridemitra.app.domain.model.FareEstimate
import com.ridemitra.app.domain.model.LuggageOption
import com.ridemitra.app.domain.model.RideBooking
import com.ridemitra.app.domain.model.RideOptionType
import com.ridemitra.app.domain.model.RidePreferences
import com.ridemitra.app.domain.model.allAirportDestinations
import com.ridemitra.app.domain.model.indianAirportsList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.roundToInt

data class PassengerUiState(
    val isLoadingProfile: Boolean = false,
    val profile: PassengerProfileResponse? = null,
    val isMatching: Boolean = false,
    val matchResponse: RideMatchResponse? = null,
    val selectedMatchItem: RideMatchItemResponse? = null,
    val isLoadingBookings: Boolean = false,
    val bookings: List<BookingResponse> = emptyList(),
    val isCheckoutInProgress: Boolean = false,
    val confirmedBooking: BookingResponse? = null,
    val lastPayment: PaymentResponse? = null,
    val lastCancellation: BookingCancellationResponse? = null,
    val selectedRefund: RefundResponse? = null,
    val errorMessage: String? = null
) {
    val activeRideBookings: List<RideBooking>
        get() = bookings
            .filter { it.status == "PENDING_PAYMENT" || it.status == "CONFIRMED" }
            .map { it.toDomainRideBooking() }

    val pastRideBookings: List<RideBooking>
        get() = bookings
            .filter { it.status == "COMPLETED" || it.status == "CANCELLED" || it.status == "EXPIRED" }
            .map { it.toDomainRideBooking() }
}

class PassengerViewModel(
    private val passengerApi: PassengerApi = NetworkModule.passengerApi
) : ViewModel() {

    private val _uiState = MutableStateFlow(PassengerUiState())
    val uiState: StateFlow<PassengerUiState> = _uiState.asStateFlow()

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun loadInitialData() {
        loadProfile()
        loadBookings()
    }

    fun loadProfile() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingProfile = true)
            when (val res = safeApiCall { passengerApi.getProfile() }) {
                is ApiResult.Success -> _uiState.value = _uiState.value.copy(
                    isLoadingProfile = false,
                    profile = res.data
                )
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(
                    isLoadingProfile = false,
                    errorMessage = res.message
                )
            }
        }
    }

    fun updateProfile(
        fullName: String?,
        phoneNumber: String?,
        preferredAirportCode: String?,
        emergencyContactName: String?,
        emergencyContactPhone: String?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingProfile = true, errorMessage = null)
            val req = UpdatePassengerProfileRequest(
                fullName = fullName?.trim()?.takeIf { it.isNotBlank() },
                phoneNumber = phoneNumber?.trim()?.takeIf { it.isNotBlank() },
                preferredAirportCode = preferredAirportCode?.trim()?.takeIf { it.isNotBlank() },
                emergencyContactName = emergencyContactName?.trim()?.takeIf { it.isNotBlank() },
                emergencyContactPhone = emergencyContactPhone?.trim()?.takeIf { it.isNotBlank() }
            )
            when (val res = safeApiCall { passengerApi.updateProfile(req) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(isLoadingProfile = false, profile = res.data)
                    onSuccess()
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(isLoadingProfile = false, errorMessage = res.message)
                }
            }
        }
    }

    fun findMatches(
        airport: Airport,
        terminal: String,
        destination: Destination,
        preferences: RidePreferences,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isMatching = true,
                errorMessage = null,
                selectedMatchItem = null
            )
            val luggageCount = when (preferences.luggage) {
                LuggageOption.HANDBAG_ONLY -> 0
                LuggageOption.ONE_TROLLEY -> 1
                LuggageOption.TWO_OR_MORE -> 2
            }
            val offsetMinutes = if (preferences.departureTiming.contains("15")) 15L else 0L
            val departureTime = Instant.now()
                .plus(30L + offsetMinutes, ChronoUnit.MINUTES)
                .toString()

            val request = RideMatchRequest(
                sourceAirportCode = airport.code,
                preferredTerminal = terminal,
                destinationName = destination.name,
                destinationLocality = destination.locality,
                preferredDepartureTime = departureTime,
                maxEarlyMinutes = 45,
                maxWaitingMinutes = preferences.maxWaitingMinutes.coerceIn(15, 240),
                maxStraightLineDistanceKm = preferences.maxDetourMinutes.toDouble().coerceIn(1.0, 50.0),
                requestedSeats = preferences.passengerCount.coerceIn(1, 7),
                requiredLuggageBags = luggageCount,
                rideOptionType = preferences.rideType.name,
                includeAlternatives = true,
                limit = 15
            )

            when (val res = safeApiCall { passengerApi.findMatches(request) }) {
                is ApiResult.Success -> {
                    val best = res.data.matches.firstOrNull() ?: res.data.alternatives.firstOrNull()
                    _uiState.value = _uiState.value.copy(
                        isMatching = false,
                        matchResponse = res.data,
                        selectedMatchItem = best
                    )
                    onComplete()
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isMatching = false,
                        matchResponse = RideMatchResponse(),
                        errorMessage = res.message
                    )
                    onComplete()
                }
            }
        }
    }

    fun selectMatchItem(item: RideMatchItemResponse) {
        _uiState.value = _uiState.value.copy(selectedMatchItem = item)
    }

    fun createBookingAndPayAdvance(
        rideId: Long,
        requestedSeats: Int,
        luggage: LuggageOption,
        rideType: RideOptionType,
        onSuccess: (BookingResponse) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCheckoutInProgress = true, errorMessage = null)
            val luggageBags = when (luggage) {
                LuggageOption.HANDBAG_ONLY -> 0
                LuggageOption.ONE_TROLLEY -> 1
                LuggageOption.TWO_OR_MORE -> 2
            }
            val bookingReq = CreateBookingRequest(
                rideId = rideId,
                requestedSeats = requestedSeats,
                luggageBagsBooked = luggageBags,
                rideOptionType = rideType.name,
                idempotencyKey = "bk-${UUID.randomUUID()}"
            )
            val bookingResult = safeApiCall { passengerApi.createBooking(bookingReq) }
            if (bookingResult is ApiResult.Error) {
                _uiState.value = _uiState.value.copy(
                    isCheckoutInProgress = false,
                    errorMessage = bookingResult.message
                )
                return@launch
            }
            val createdBooking = (bookingResult as ApiResult.Success).data

            // Initiate 10% advance deposit on backend
            val initReq = InitiatePaymentRequest(
                bookingId = createdBooking.bookingId,
                paymentType = "ADVANCE_DEPOSIT",
                idempotencyKey = "pay-${UUID.randomUUID()}"
            )
            val initResult = safeApiCall { passengerApi.initiatePayment(initReq) }
            if (initResult is ApiResult.Error) {
                _uiState.value = _uiState.value.copy(
                    isCheckoutInProgress = false,
                    confirmedBooking = createdBooking,
                    errorMessage = "Booking created (${createdBooking.bookingReference}), payment initiation failed: ${initResult.message}"
                )
                loadBookings()
                return@launch
            }
            val initiatedPayment = (initResult as ApiResult.Success).data
            val gatewayOrderId = initiatedPayment.gatewayOrderId.orEmpty()
            val sandboxPaymentId = "pay_sbx_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val signature = SandboxPaymentHelper.computePaymentSignature(gatewayOrderId, sandboxPaymentId)

            val verifyResult = safeApiCall {
                passengerApi.verifyPayment(
                    VerifyPaymentRequest(
                        transactionReference = initiatedPayment.transactionReference,
                        gatewayOrderId = gatewayOrderId,
                        gatewayPaymentId = sandboxPaymentId,
                        gatewaySignature = signature
                    )
                )
            }
            when (verifyResult) {
                is ApiResult.Success -> {
                    val refreshedBooking = when (val refreshed = safeApiCall { passengerApi.getBooking(createdBooking.bookingId) }) {
                        is ApiResult.Success -> refreshed.data
                        is ApiResult.Error -> createdBooking.copy(
                            status = "CONFIRMED",
                            paidAmount = verifyResult.data.amount
                        )
                    }
                    _uiState.value = _uiState.value.copy(
                        isCheckoutInProgress = false,
                        confirmedBooking = refreshedBooking,
                        lastPayment = verifyResult.data
                    )
                    loadBookings()
                    onSuccess(refreshedBooking)
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isCheckoutInProgress = false,
                        errorMessage = "Payment verification failed: ${verifyResult.message}"
                    )
                    loadBookings()
                }
            }
        }
    }

    fun loadBookings() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingBookings = true)
            when (val res = safeApiCall { passengerApi.getBookings(page = 0, size = 50) }) {
                is ApiResult.Success -> _uiState.value = _uiState.value.copy(
                    isLoadingBookings = false,
                    bookings = res.data.content
                )
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(
                    isLoadingBookings = false,
                    errorMessage = res.message
                )
            }
        }
    }

    fun cancelBooking(
        bookingId: Long,
        reason: String,
        onResult: (BookingCancellationResponse) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingBookings = true, errorMessage = null)
            val validReason = if (reason.trim().length >= 10) reason.trim() else "Passenger cancelled booking via RideMitra app."
            when (val res = safeApiCall { passengerApi.cancelBooking(bookingId, CancelBookingRequest(validReason)) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoadingBookings = false,
                        lastCancellation = res.data,
                        selectedRefund = res.data.refund
                    )
                    loadBookings()
                    onResult(res.data)
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoadingBookings = false,
                        errorMessage = res.message
                    )
                }
            }
        }
    }

    fun loadRefundForBooking(bookingId: Long) {
        viewModelScope.launch {
            when (val res = safeApiCall { passengerApi.getBookingRefund(bookingId) }) {
                is ApiResult.Success -> _uiState.value = _uiState.value.copy(selectedRefund = res.data)
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(errorMessage = res.message)
            }
        }
    }

    companion object {
        fun buildAuthoritativeFareEstimate(
            matchItem: RideMatchItemResponse,
            rideType: RideOptionType,
            requestedSeats: Int
        ): FareEstimate {
            val ride = matchItem.ride
            val unitFare = ride.farePerPassenger
            val seatsCharged = if (rideType == RideOptionType.SOLO_RIDE) ride.totalOfferedSeats else requestedSeats
            val original = (unitFare * seatsCharged)
            val discount = if (rideType == RideOptionType.SOLO_RIDE) ((original * 0.10) * 100.0).roundToInt() / 100.0 else 0.0
            val total = ((original - discount) * 100.0).roundToInt() / 100.0
            val advance = ((total * 0.10) * 100.0).roundToInt() / 100.0
            val remaining = ((total - advance) * 100.0).roundToInt() / 100.0
            val refund = ((total * 0.05) * 100.0).roundToInt() / 100.0
            return FareEstimate(
                originalFare = original,
                discountAmount = discount,
                finalEstimatedFare = total,
                advanceDepositRequired = advance,
                remainingBalancePayable = remaining,
                eligibleCancellationRefund = refund,
                routeDistanceKm = ride.estimatedDistanceKm ?: 0.0,
                routeDurationMinutes = ride.estimatedDurationMinutes ?: 0,
                isSolo = rideType == RideOptionType.SOLO_RIDE,
                baseFare = unitFare,
                distanceCharge = 0.0,
                timeCharge = 0.0,
                airportTollFee = 0.0,
                isConfirmed = false
            )
        }
    }
}

fun BookingResponse.toDomainRideBooking(): RideBooking {
    val airport = indianAirportsList.firstOrNull { it.code.equals(sourceAirportCode, ignoreCase = true) }
        ?: indianAirportsList.first()
    val destination = allAirportDestinations.firstOrNull {
        it.name.equals(destinationName, ignoreCase = true)
    } ?: Destination(
        name = destinationName,
        locality = destinationLocality,
        distanceKm = 0.0,
        estimatedDurationMinutes = 0,
        airportCode = sourceAirportCode
    )
    val mappedStatus = when (status.uppercase()) {
        "PENDING_PAYMENT" -> BookingStatus.PENDING_MATCH
        "CONFIRMED" -> BookingStatus.CONFIRMED
        "COMPLETED" -> BookingStatus.COMPLETED
        "CANCELLED", "EXPIRED" -> BookingStatus.CANCELLED
        else -> BookingStatus.PENDING_MATCH
    }
    val formattedDeparture = try {
        DateTimeFormatter.ofPattern("dd MMM, HH:mm")
            .withZone(ZoneId.systemDefault())
            .format(Instant.parse(departureTime))
    } catch (_: Exception) {
        departureTime
    }
    val optionType = if (rideOptionType.equals("SOLO_RIDE", ignoreCase = true)) {
        RideOptionType.SOLO_RIDE
    } else {
        RideOptionType.SHARED_POOL
    }
    val luggage = when {
        luggageBagsBooked <= 0 -> LuggageOption.HANDBAG_ONLY
        luggageBagsBooked == 1 -> LuggageOption.ONE_TROLLEY
        else -> LuggageOption.TWO_OR_MORE
    }
    return RideBooking(
        bookingId = bookingId.toString(),
        airport = airport,
        terminal = pickupTerminal,
        pickupPillar = pickupPillar ?: "$pickupTerminal Pillar",
        destination = destination,
        rideType = optionType,
        fareEstimate = FareEstimate(
            originalFare = originalAmount,
            discountAmount = discountAmount,
            finalEstimatedFare = finalAmount,
            advanceDepositRequired = if (paidAmount > 0) paidAmount else advanceAmount,
            remainingBalancePayable = remainingAmount,
            eligibleCancellationRefund = ((finalAmount * 0.05) * 100.0).roundToInt() / 100.0,
            routeDistanceKm = destination.distanceKm,
            routeDurationMinutes = destination.estimatedDurationMinutes,
            isSolo = optionType == RideOptionType.SOLO_RIDE,
            baseFare = unitFare,
            distanceCharge = 0.0,
            timeCharge = 0.0,
            airportTollFee = 0.0,
            isConfirmed = status == "CONFIRMED"
        ),
        status = mappedStatus,
        scheduledDepartureTime = formattedDeparture,
        passengerCount = requestedSeats,
        luggage = luggage,
        driverVehicleInfo = DriverVehicleInfo(
            driverName = driverName,
            rating = 4.8,
            vehicleModel = vehicleCategory,
            vehicleNumber = vehicleRegistrationNumber,
            vehicleTotalCapacity = seatsBooked + 1,
            allowedPassengerCapacity = seatsBooked
        ),
        startOtp = bookingReference.takeLast(4)
    )
}
