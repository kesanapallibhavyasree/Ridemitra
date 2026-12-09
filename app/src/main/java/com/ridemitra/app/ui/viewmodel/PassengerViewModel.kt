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
    val refundsByBookingId: Map<Long, RefundResponse> = emptyMap(),
    val isCreatingBooking: Boolean = false,
    val isInitiatingPayment: Boolean = false,
    val isVerifyingPayment: Boolean = false,
    val pendingBooking: BookingResponse? = null,
    val initiatedPayment: PaymentResponse? = null,
    val paymentFailureReason: String? = null,
    val confirmedBooking: BookingResponse? = null,
    val lastPayment: PaymentResponse? = null,
    val lastCancellation: BookingCancellationResponse? = null,
    val selectedRefund: RefundResponse? = null,
    val errorMessage: String? = null
) {
    val isCheckoutInProgress: Boolean
        get() = isInitiatingPayment || isVerifyingPayment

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
                maxWaitingMinutes = preferences.maxWaitingMinutes.coerceIn(120, 240),
                maxStraightLineDistanceKm = preferences.maxDetourMinutes.toDouble().coerceIn(1.0, 50.0),
                requestedSeats = preferences.passengerCount.coerceIn(1, 7),
                requiredLuggageBags = luggageCount,
                rideOptionType = preferences.rideType.name,
                includeAlternatives = true,
                limit = 15
            )

            when (val res = safeApiCall { passengerApi.findMatches(request) }) {
                is ApiResult.Success -> {
                    var matchResponse = res.data
                    if (matchResponse.matches.isEmpty() && matchResponse.alternatives.isEmpty()) {
                        val searchRes = safeApiCall {
                            passengerApi.searchRides(
                                airportCode = airport.code,
                                minSeats = preferences.passengerCount.coerceIn(1, 7),
                                page = 0,
                                size = 15
                            )
                        }
                        if (searchRes is ApiResult.Success && searchRes.data.content.isNotEmpty()) {
                            val eligibleAlt = searchRes.data.content
                                .filter { r ->
                                    r.availableLuggageBags >= luggageCount &&
                                        (preferences.rideType != RideOptionType.SOLO_RIDE || r.availableSeats == r.totalOfferedSeats)
                                }
                                .map { r ->
                                    RideMatchItemResponse(
                                        ride = r,
                                        matchScore = 60.0,
                                        matchQuality = "ALTERNATIVE",
                                        matchReasons = listOf("Scheduled ride from ${r.sourceAirportCode} (${r.pickupTerminal})")
                                    )
                                }
                            if (eligibleAlt.isNotEmpty()) {
                                matchResponse = RideMatchResponse(
                                    exactMatchCount = 0,
                                    alternativeCount = eligibleAlt.size,
                                    matches = emptyList(),
                                    alternatives = eligibleAlt,
                                    summaryMessage = "Showing ${eligibleAlt.size} eligible scheduled ride(s) from ${airport.code}."
                                )
                            }
                        }
                    }
                    val best = matchResponse.matches.firstOrNull() ?: matchResponse.alternatives.firstOrNull()
                    _uiState.value = _uiState.value.copy(
                        isMatching = false,
                        matchResponse = matchResponse,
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
        _uiState.value = _uiState.value.copy(
            selectedMatchItem = item,
            pendingBooking = null,
            initiatedPayment = null,
            confirmedBooking = null,
            paymentFailureReason = null,
            errorMessage = null
        )
    }

    fun setPendingBookingForPayment(booking: BookingResponse) {
        val currentPaymentMatches = _uiState.value.initiatedPayment?.bookingId == booking.bookingId
        _uiState.value = _uiState.value.copy(
            pendingBooking = booking,
            initiatedPayment = if (currentPaymentMatches) _uiState.value.initiatedPayment else null,
            confirmedBooking = null,
            paymentFailureReason = null,
            errorMessage = null
        )
    }

    fun createPendingBooking(
        rideId: Long,
        requestedSeats: Int,
        luggage: LuggageOption,
        rideType: RideOptionType,
        idempotencyKey: String,
        onSuccess: (BookingResponse) -> Unit
    ) {
        if (_uiState.value.isCreatingBooking) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isCreatingBooking = true,
                errorMessage = null,
                paymentFailureReason = null,
                initiatedPayment = null,
                confirmedBooking = null
            )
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
                idempotencyKey = idempotencyKey
            )
            when (val bookingResult = safeApiCall { passengerApi.createBooking(bookingReq) }) {
                is ApiResult.Success -> {
                    val created = bookingResult.data
                    if (created.status == "CANCELLED" || created.status == "EXPIRED") {
                        _uiState.value = _uiState.value.copy(
                            isCreatingBooking = false,
                            pendingBooking = null,
                            initiatedPayment = null,
                            confirmedBooking = null,
                            errorMessage = created.cancellationReason
                                ?: "Booking ${created.bookingReference} is ${created.status}. Please create a new booking."
                        )
                        loadBookings()
                    } else {
                        _uiState.value = _uiState.value.copy(
                            isCreatingBooking = false,
                            pendingBooking = created,
                            initiatedPayment = null,
                            confirmedBooking = if (created.status == "CONFIRMED") created else null
                        )
                        loadBookings()
                        onSuccess(created)
                    }
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isCreatingBooking = false,
                        errorMessage = bookingResult.message
                    )
                }
            }
        }
    }

    /**
     * Step 1 on the Payment Screen: creates or reuses an INITIATED payment order without verifying
     * or confirming the booking. Explicit passenger click on "Pay Test Advance" is required next.
     */
    fun initiateAdvancePaymentOrder(
        bookingId: Long,
        paymentIdempotencyKey: String = "pay-adv-$bookingId"
    ) {
        if (_uiState.value.isInitiatingPayment || _uiState.value.isVerifyingPayment) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isInitiatingPayment = true,
                errorMessage = null,
                paymentFailureReason = null
            )

            val latestBooking = when (val bookingRes = safeApiCall { passengerApi.getBooking(bookingId) }) {
                is ApiResult.Success -> bookingRes.data
                is ApiResult.Error -> _uiState.value.pendingBooking
            }

            if (latestBooking != null && latestBooking.status == "CONFIRMED") {
                _uiState.value = _uiState.value.copy(
                    isInitiatingPayment = false,
                    pendingBooking = null,
                    confirmedBooking = latestBooking
                )
                return@launch
            }

            if (latestBooking != null && latestBooking.status != "PENDING_PAYMENT") {
                _uiState.value = _uiState.value.copy(
                    isInitiatingPayment = false,
                    pendingBooking = latestBooking,
                    paymentFailureReason = latestBooking.cancellationReason ?: "Booking is ${latestBooking.status}."
                )
                loadBookings()
                return@launch
            }

            val existingPayments = safeApiCall { passengerApi.getBookingPayments(bookingId) }
            if (existingPayments is ApiResult.Success) {
                val activeInitiated = existingPayments.data.lastOrNull {
                    it.paymentType == "ADVANCE_DEPOSIT" && it.status == "INITIATED"
                }
                if (activeInitiated != null) {
                    _uiState.value = _uiState.value.copy(
                        isInitiatingPayment = false,
                        pendingBooking = latestBooking ?: _uiState.value.pendingBooking,
                        initiatedPayment = activeInitiated
                    )
                    return@launch
                }
            }

            val initReq = InitiatePaymentRequest(
                bookingId = bookingId,
                paymentType = "ADVANCE_DEPOSIT",
                idempotencyKey = paymentIdempotencyKey
            )
            when (val initResult = safeApiCall { passengerApi.initiatePayment(initReq) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isInitiatingPayment = false,
                        pendingBooking = latestBooking ?: _uiState.value.pendingBooking,
                        initiatedPayment = initResult.data
                    )
                }
                is ApiResult.Error -> {
                    val refreshedAfterErr = when (val bRes = safeApiCall { passengerApi.getBooking(bookingId) }) {
                        is ApiResult.Success -> bRes.data
                        is ApiResult.Error -> latestBooking ?: _uiState.value.pendingBooking
                    }
                    _uiState.value = _uiState.value.copy(
                        isInitiatingPayment = false,
                        pendingBooking = refreshedAfterErr,
                        paymentFailureReason = initResult.message,
                        errorMessage = initResult.message
                    )
                    loadBookings()
                }
            }
        }
    }

    /**
     * Step 2 on the Payment Screen: runs ONLY when the passenger explicitly clicks "Pay Test Advance".
     * Calls backend verifyPayment and confirms navigation solely when backend returns CAPTURED + CONFIRMED.
     */
    fun verifyAdvancePayment(
        bookingId: Long,
        paymentIdempotencyKey: String = "pay-adv-$bookingId",
        onConfirmed: (BookingResponse) -> Unit
    ) {
        if (_uiState.value.isVerifyingPayment || _uiState.value.isInitiatingPayment) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isVerifyingPayment = true,
                errorMessage = null,
                paymentFailureReason = null
            )

            var orderPayment = _uiState.value.initiatedPayment?.takeIf {
                it.bookingId == bookingId && it.status == "INITIATED" && !it.gatewayOrderId.isNullOrBlank()
            }
            if (orderPayment == null) {
                val initReq = InitiatePaymentRequest(
                    bookingId = bookingId,
                    paymentType = "ADVANCE_DEPOSIT",
                    idempotencyKey = paymentIdempotencyKey
                )
                when (val initRes = safeApiCall { passengerApi.initiatePayment(initReq) }) {
                    is ApiResult.Success -> {
                        orderPayment = initRes.data
                        _uiState.value = _uiState.value.copy(initiatedPayment = orderPayment)
                    }
                    is ApiResult.Error -> {
                        val latestBooking = when (val bRes = safeApiCall { passengerApi.getBooking(bookingId) }) {
                            is ApiResult.Success -> bRes.data
                            is ApiResult.Error -> _uiState.value.pendingBooking
                        }
                        _uiState.value = _uiState.value.copy(
                            isVerifyingPayment = false,
                            pendingBooking = latestBooking,
                            paymentFailureReason = initRes.message,
                            errorMessage = initRes.message
                        )
                        loadBookings()
                        return@launch
                    }
                }
            }

            val gatewayOrderId = orderPayment.gatewayOrderId.orEmpty()
            val sandboxPaymentId = "pay_sbx_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val signature = SandboxPaymentHelper.computePaymentSignature(gatewayOrderId, sandboxPaymentId)

            val verifyResult = safeApiCall {
                passengerApi.verifyPayment(
                    VerifyPaymentRequest(
                        transactionReference = orderPayment.transactionReference,
                        gatewayOrderId = gatewayOrderId,
                        gatewayPaymentId = sandboxPaymentId,
                        gatewaySignature = signature
                    )
                )
            }
            when (verifyResult) {
                is ApiResult.Success -> {
                    val payment = verifyResult.data
                    val bookingRes = safeApiCall { passengerApi.getBooking(bookingId) }
                    val refreshedBooking = (bookingRes as? ApiResult.Success)?.data
                    if (payment.status == "CAPTURED" && refreshedBooking?.status == "CONFIRMED") {
                        _uiState.value = _uiState.value.copy(
                            isVerifyingPayment = false,
                            pendingBooking = null,
                            initiatedPayment = payment,
                            confirmedBooking = refreshedBooking,
                            lastPayment = payment
                        )
                        loadBookings()
                        onConfirmed(refreshedBooking)
                    } else {
                        val msg = if (refreshedBooking != null && refreshedBooking.status != "CONFIRMED") {
                            "Payment status: ${payment.status}, booking status: ${refreshedBooking.status}."
                        } else {
                            (bookingRes as? ApiResult.Error)?.message ?: "Unable to verify confirmed booking state."
                        }
                        _uiState.value = _uiState.value.copy(
                            isVerifyingPayment = false,
                            pendingBooking = refreshedBooking ?: _uiState.value.pendingBooking,
                            initiatedPayment = payment,
                            confirmedBooking = null,
                            paymentFailureReason = msg,
                            errorMessage = msg
                        )
                        loadBookings()
                    }
                }
                is ApiResult.Error -> {
                    val latestBooking = (safeApiCall { passengerApi.getBooking(bookingId) } as? ApiResult.Success)?.data
                    val latestPayments = (safeApiCall { passengerApi.getBookingPayments(bookingId) } as? ApiResult.Success)?.data
                    _uiState.value = _uiState.value.copy(
                        isVerifyingPayment = false,
                        pendingBooking = latestBooking ?: _uiState.value.pendingBooking,
                        initiatedPayment = latestPayments?.lastOrNull() ?: _uiState.value.initiatedPayment,
                        confirmedBooking = null,
                        paymentFailureReason = verifyResult.message,
                        errorMessage = "Payment verification failed: ${verifyResult.message}"
                    )
                    loadBookings()
                }
            }
        }
    }

    /**
     * Explicit Sandbox failure test: sends an invalid HMAC signature so the backend rejects it,
     * marks the payment FAILED, and releases reserved seats without confirming the booking.
     */
    fun simulateFailedSandboxPayment(
        bookingId: Long,
        paymentIdempotencyKey: String = "pay-adv-$bookingId"
    ) {
        if (_uiState.value.isVerifyingPayment || _uiState.value.isInitiatingPayment) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isVerifyingPayment = true,
                errorMessage = null,
                paymentFailureReason = null
            )
            var orderPayment = _uiState.value.initiatedPayment?.takeIf {
                it.bookingId == bookingId && it.status == "INITIATED" && !it.gatewayOrderId.isNullOrBlank()
            }
            if (orderPayment == null) {
                val initRes = safeApiCall {
                    passengerApi.initiatePayment(
                        InitiatePaymentRequest(bookingId, "ADVANCE_DEPOSIT", paymentIdempotencyKey)
                    )
                }
                if (initRes is ApiResult.Success) {
                    orderPayment = initRes.data
                } else {
                    val errMsg = (initRes as ApiResult.Error).message
                    val latestBooking = (safeApiCall { passengerApi.getBooking(bookingId) } as? ApiResult.Success)?.data
                    _uiState.value = _uiState.value.copy(
                        isVerifyingPayment = false,
                        pendingBooking = latestBooking ?: _uiState.value.pendingBooking,
                        paymentFailureReason = errMsg,
                        errorMessage = errMsg
                    )
                    loadBookings()
                    return@launch
                }
            }

            val verifyRes = safeApiCall {
                passengerApi.verifyPayment(
                    VerifyPaymentRequest(
                        transactionReference = orderPayment.transactionReference,
                        gatewayOrderId = orderPayment.gatewayOrderId.orEmpty(),
                        gatewayPaymentId = "pay_sbx_failed",
                        gatewaySignature = "invalid_sandbox_signature"
                    )
                )
            }
            val latestBooking = (safeApiCall { passengerApi.getBooking(bookingId) } as? ApiResult.Success)?.data
            val latestPayments = (safeApiCall { passengerApi.getBookingPayments(bookingId) } as? ApiResult.Success)?.data
            val failureText = (verifyRes as? ApiResult.Error)?.message ?: "Sandbox payment failed; reserved seats released."
            _uiState.value = _uiState.value.copy(
                isVerifyingPayment = false,
                pendingBooking = latestBooking ?: _uiState.value.pendingBooking,
                initiatedPayment = latestPayments?.lastOrNull() ?: orderPayment.copy(
                    status = "FAILED",
                    failureReason = failureText
                ),
                confirmedBooking = null,
                paymentFailureReason = failureText,
                errorMessage = failureText
            )
            loadBookings()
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
                    val currentPending = _uiState.value.pendingBooking
                    val currentConfirmed = _uiState.value.confirmedBooking
                    val updatedRefunds = _uiState.value.refundsByBookingId.toMutableMap()
                    updatedRefunds[bookingId] = res.data.refund
                    _uiState.value = _uiState.value.copy(
                        isLoadingBookings = false,
                        pendingBooking = if (currentPending?.bookingId == bookingId) res.data.booking else currentPending,
                        confirmedBooking = if (currentConfirmed?.bookingId == bookingId) null else currentConfirmed,
                        lastCancellation = res.data,
                        selectedRefund = res.data.refund,
                        refundsByBookingId = updatedRefunds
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
                is ApiResult.Success -> {
                    val updatedMap = _uiState.value.refundsByBookingId.toMutableMap()
                    updatedMap[bookingId] = res.data
                    _uiState.value = _uiState.value.copy(
                        selectedRefund = res.data,
                        refundsByBookingId = updatedMap
                    )
                }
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
            val totalTripFare = ((ride.farePerPassenger * ride.totalOfferedSeats) * 100.0).roundToInt() / 100.0
            val sharingCount = if (rideType == RideOptionType.SOLO_RIDE) 1 else (ride.totalOfferedSeats - ride.availableSeats + requestedSeats).coerceAtLeast(1)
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
                isConfirmed = false,
                sharingPassengerCount = sharingCount,
                totalSharedTripFare = totalTripFare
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
    val departureMillis = try {
        Instant.parse(departureTime).toEpochMilli()
    } catch (_: Exception) {
        System.currentTimeMillis() + 3600_000L * 2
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
    val remainingPayable = if (paidAmount > 0.0) {
        (finalAmount - paidAmount).coerceAtLeast(0.0)
    } else {
        remainingAmount
    }
    val refundEligible = if (paidAmount > 0.0) {
        minOf(((finalAmount * 0.05) * 100.0).roundToInt() / 100.0, paidAmount)
    } else {
        0.0
    }
    return RideBooking(
        bookingId = bookingId.toString(),
        bookingReference = bookingReference,
        airport = airport,
        terminal = pickupTerminal,
        pickupPillar = pickupPillar ?: "$pickupTerminal Pillar",
        destination = destination,
        rideType = optionType,
        fareEstimate = FareEstimate(
            originalFare = originalAmount,
            discountAmount = discountAmount,
            finalEstimatedFare = finalAmount,
            advanceDepositRequired = if (paidAmount > 0.0) paidAmount else advanceAmount,
            remainingBalancePayable = remainingPayable,
            eligibleCancellationRefund = refundEligible,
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
        departureTimestampMs = departureMillis,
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
