package com.ridemitra.app.ui.screens.passenger

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ridemitra.app.domain.model.Airport
import com.ridemitra.app.domain.model.BookingStatus
import com.ridemitra.app.domain.model.Destination
import com.ridemitra.app.domain.model.DriverVehicleInfo
import com.ridemitra.app.domain.model.FareEstimate
import com.ridemitra.app.domain.model.FlightInfo
import com.ridemitra.app.domain.model.RideBooking
import com.ridemitra.app.domain.model.RideOptionType
import com.ridemitra.app.domain.model.RidePreferences
import com.ridemitra.app.domain.model.UserProfile
import com.ridemitra.app.domain.model.allAirportDestinations
import com.ridemitra.app.domain.model.indianAirportsList
import com.ridemitra.app.domain.pricing.AirportPricingEngine
import com.ridemitra.app.navigation.BottomNavItem
import com.ridemitra.app.navigation.RideMitraBottomNavigation
import com.ridemitra.app.navigation.passengerBottomNavItems
import com.ridemitra.app.ui.theme.BackgroundLight
import com.ridemitra.app.ui.viewmodel.AuthViewModel
import com.ridemitra.app.ui.viewmodel.PassengerViewModel
import com.ridemitra.app.ui.viewmodel.toDomainRideBooking
import kotlinx.coroutines.launch

/**
 * Passenger sub-screen destination enum inside the Passenger Experience.
 */
enum class PassengerSubScreen {
    HOME,
    AIRPORT_SELECTION,
    FLIGHT_DETAILS,
    DESTINATION_SEARCH,
    MAP_PREVIEW,
    PASSENGER_LUGGAGE,
    TRIP_TIMING,
    RIDE_CATEGORY,
    RIDE_MATCHING,
    MATCHING_RESULTS,
    DRIVER_VEHICLE_DETAILS,
    FARE_BREAKDOWN,
    PAYMENT,
    RIDE_REQUEST_STATUS,
    BOOKING_CONFIRMATION,
    RIDE_HISTORY,
    NOTIFICATIONS,
    SAFETY_SOS
}

@Composable
fun PassengerMainScreen(
    onNavigateBackToRole: () -> Unit,
    modifier: Modifier = Modifier,
    passengerViewModel: PassengerViewModel = viewModel(),
    authViewModel: AuthViewModel = viewModel()
) {
    val passengerState by passengerViewModel.uiState.collectAsState()

    var currentTab by remember { mutableStateOf<BottomNavItem>(BottomNavItem.PassengerHome) }
    var currentSubScreen by remember { mutableStateOf(PassengerSubScreen.HOME) }

    // Passenger Journey State across the session
    var selectedAirport by remember { mutableStateOf(indianAirportsList[0]) } // Default to DEL
    var selectedTerminal by remember { mutableStateOf(indianAirportsList[0].defaultTerminal) }
    var flightInfo by remember { mutableStateOf(FlightInfo()) }
    var selectedDestination by remember { mutableStateOf<Destination?>(allAirportDestinations[0]) }
    var ridePreferences by remember { mutableStateOf(RidePreferences()) }

    val activeBookingsList = passengerState.activeRideBookings
    val pastBookingsList = passengerState.pastRideBookings

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var bookingAttemptNonce by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        passengerViewModel.loadInitialData()
    }

    LaunchedEffect(currentTab) {
        if (currentTab == BottomNavItem.PassengerMyRides) {
            passengerViewModel.loadBookings()
        }
    }

    // Authoritative backend pricing when a matched ride is selected; local estimate only as pre-match preview
    val dynamicFare: FareEstimate = remember(
        passengerState.selectedMatchItem,
        selectedDestination,
        ridePreferences,
        selectedAirport
    ) {
        val selectedMatch = passengerState.selectedMatchItem
        if (selectedMatch != null) {
            PassengerViewModel.buildAuthoritativeFareEstimate(
                matchItem = selectedMatch,
                rideType = ridePreferences.rideType,
                requestedSeats = ridePreferences.passengerCount
            )
        } else {
            val dest = selectedDestination ?: allAirportDestinations[0]
            AirportPricingEngine.calculateFare(
                distanceKm = dest.distanceKm,
                durationMinutes = dest.estimatedDurationMinutes,
                rideType = ridePreferences.rideType,
                passengerCount = ridePreferences.passengerCount,
                airportTollFee = selectedAirport.baseTollFee
            )
        }
    }

    // Hardware back press handler
    BackHandler(enabled = currentSubScreen != PassengerSubScreen.HOME || currentTab != BottomNavItem.PassengerHome) {
        if (currentSubScreen != PassengerSubScreen.HOME) {
            currentSubScreen = when (currentSubScreen) {
                PassengerSubScreen.AIRPORT_SELECTION -> PassengerSubScreen.HOME
                PassengerSubScreen.FLIGHT_DETAILS -> PassengerSubScreen.HOME
                PassengerSubScreen.DESTINATION_SEARCH -> PassengerSubScreen.HOME
                PassengerSubScreen.MAP_PREVIEW -> PassengerSubScreen.DESTINATION_SEARCH
                PassengerSubScreen.PASSENGER_LUGGAGE -> PassengerSubScreen.HOME
                PassengerSubScreen.TRIP_TIMING -> PassengerSubScreen.PASSENGER_LUGGAGE
                PassengerSubScreen.RIDE_CATEGORY -> PassengerSubScreen.TRIP_TIMING
                PassengerSubScreen.RIDE_MATCHING -> PassengerSubScreen.RIDE_CATEGORY
                PassengerSubScreen.MATCHING_RESULTS -> PassengerSubScreen.RIDE_CATEGORY
                PassengerSubScreen.DRIVER_VEHICLE_DETAILS -> PassengerSubScreen.MATCHING_RESULTS
                PassengerSubScreen.FARE_BREAKDOWN -> PassengerSubScreen.DRIVER_VEHICLE_DETAILS
                PassengerSubScreen.PAYMENT -> {
                    currentTab = BottomNavItem.PassengerMyRides
                    PassengerSubScreen.HOME
                }
                PassengerSubScreen.RIDE_REQUEST_STATUS -> PassengerSubScreen.HOME
                PassengerSubScreen.BOOKING_CONFIRMATION -> PassengerSubScreen.HOME
                PassengerSubScreen.RIDE_HISTORY -> PassengerSubScreen.HOME
                PassengerSubScreen.NOTIFICATIONS -> PassengerSubScreen.HOME
                PassengerSubScreen.SAFETY_SOS -> PassengerSubScreen.HOME
                PassengerSubScreen.HOME -> PassengerSubScreen.HOME
            }
        } else {
            currentTab = BottomNavItem.PassengerHome
        }
    }

    val isTopLevelScreen = currentSubScreen == PassengerSubScreen.HOME

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (isTopLevelScreen) {
                RideMitraBottomNavigation(
                    items = passengerBottomNavItems,
                    currentRoute = currentTab.route,
                    onItemClick = { item ->
                        currentTab = item
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundLight)
                .padding(innerPadding)
        ) {
            if (currentSubScreen != PassengerSubScreen.HOME) {
                // Sub-screen navigation within Passenger experience
                AnimatedContent(
                    targetState = currentSubScreen,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(250)) togetherWith fadeOut(animationSpec = tween(200))
                    },
                    label = "subScreenAnim"
                ) { target ->
                    when (target) {
                        PassengerSubScreen.AIRPORT_SELECTION -> {
                            AirportSelectionScreen(
                                currentAirport = selectedAirport,
                                selectedTerminal = selectedTerminal,
                                onAirportSelected = { airport, terminal ->
                                    selectedAirport = airport
                                    selectedTerminal = terminal
                                    // Reset destination to matching airport
                                    selectedDestination = allAirportDestinations.firstOrNull { it.airportCode == airport.code }
                                    currentSubScreen = PassengerSubScreen.HOME
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Airport changed to ${airport.city} (${airport.code})")
                                    }
                                },
                                onBackClick = { currentSubScreen = PassengerSubScreen.HOME }
                            )
                        }

                        PassengerSubScreen.FLIGHT_DETAILS -> {
                            FlightDetailsScreen(
                                currentAirport = selectedAirport,
                                existingFlightInfo = flightInfo,
                                onSaveFlightInfo = { info ->
                                    flightInfo = info
                                    currentSubScreen = PassengerSubScreen.HOME
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Flight ${info.flightNumber} connected for delayed-pickup protection")
                                    }
                                },
                                onSkip = { currentSubScreen = PassengerSubScreen.HOME },
                                onBackClick = { currentSubScreen = PassengerSubScreen.HOME }
                            )
                        }

                        PassengerSubScreen.DESTINATION_SEARCH -> {
                            DestinationSearchScreen(
                                airport = selectedAirport,
                                currentDestination = selectedDestination,
                                onDestinationSelected = { dest ->
                                    selectedDestination = dest
                                    currentSubScreen = PassengerSubScreen.PASSENGER_LUGGAGE
                                },
                                onOpenMapPicker = {
                                    currentSubScreen = PassengerSubScreen.MAP_PREVIEW
                                },
                                onBackClick = { currentSubScreen = PassengerSubScreen.HOME }
                            )
                        }

                        PassengerSubScreen.MAP_PREVIEW -> {
                            MapDestinationScreen(
                                airport = selectedAirport,
                                initialDestination = selectedDestination,
                                onConfirmDestination = { dest ->
                                    selectedDestination = dest
                                    currentSubScreen = PassengerSubScreen.PASSENGER_LUGGAGE
                                },
                                onBackClick = { currentSubScreen = PassengerSubScreen.DESTINATION_SEARCH }
                            )
                        }

                        PassengerSubScreen.PASSENGER_LUGGAGE -> {
                            PassengerLuggageScreen(
                                currentPreferences = ridePreferences,
                                onSavePreferences = { prefs ->
                                    ridePreferences = prefs
                                    currentSubScreen = PassengerSubScreen.TRIP_TIMING
                                },
                                onBackClick = { currentSubScreen = PassengerSubScreen.DESTINATION_SEARCH }
                            )
                        }

                        PassengerSubScreen.TRIP_TIMING -> {
                            TripTimingPreferencesScreen(
                                currentPreferences = ridePreferences,
                                onSavePreferences = { prefs ->
                                    ridePreferences = prefs
                                    currentSubScreen = PassengerSubScreen.RIDE_CATEGORY
                                },
                                onBackClick = { currentSubScreen = PassengerSubScreen.PASSENGER_LUGGAGE }
                            )
                        }

                        PassengerSubScreen.RIDE_CATEGORY -> {
                            RideCategorySelectionScreen(
                                airport = selectedAirport,
                                destination = selectedDestination ?: allAirportDestinations[0],
                                preferences = ridePreferences,
                                onCategorySelected = { category ->
                                    ridePreferences = ridePreferences.copy(rideType = category)
                                    currentSubScreen = PassengerSubScreen.RIDE_MATCHING
                                },
                                onBackClick = { currentSubScreen = PassengerSubScreen.TRIP_TIMING }
                            )
                        }

                        PassengerSubScreen.RIDE_MATCHING -> {
                            RideMatchingScreen(
                                airport = selectedAirport,
                                destination = selectedDestination ?: allAirportDestinations[0],
                                rideType = ridePreferences.rideType,
                                onStartMatching = {
                                    passengerViewModel.findMatches(
                                        airport = selectedAirport,
                                        terminal = selectedTerminal,
                                        destination = selectedDestination ?: allAirportDestinations[0],
                                        preferences = ridePreferences
                                    ) {
                                        currentSubScreen = PassengerSubScreen.MATCHING_RESULTS
                                    }
                                },
                                onMatchFound = {
                                    currentSubScreen = PassengerSubScreen.MATCHING_RESULTS
                                },
                                onCancelMatching = {
                                    currentSubScreen = PassengerSubScreen.RIDE_CATEGORY
                                }
                            )
                        }

                        PassengerSubScreen.MATCHING_RESULTS -> {
                            val resolvedPillar = selectedAirport.pickupPillars.firstOrNull {
                                it.contains(selectedTerminal.split(" ").firstOrNull().orEmpty(), ignoreCase = true)
                            } ?: selectedAirport.pickupPillars.firstOrNull() ?: "Arrival Pillar"
                            MatchingResultsScreen(
                                airport = selectedAirport,
                                destination = selectedDestination ?: allAirportDestinations[0],
                                rideType = ridePreferences.rideType,
                                fareEstimate = dynamicFare,
                                backendMatches = passengerState.matchResponse,
                                selectedMatchItem = passengerState.selectedMatchItem,
                                onSelectMatchItem = { passengerViewModel.selectMatchItem(it) },
                                matchErrorMessage = passengerState.errorMessage,
                                onRetryMatching = {
                                    currentSubScreen = PassengerSubScreen.RIDE_MATCHING
                                },
                                pickupTerminal = selectedTerminal,
                                pickupPillar = resolvedPillar,
                                preferences = ridePreferences,
                                isCreatingRequest = passengerState.isCreatingBooking,
                                onBookAirportRequest = { sharingCount ->
                                    val dest = selectedDestination ?: allAirportDestinations[0]
                                    passengerViewModel.createRideRequest(
                                        airport = selectedAirport,
                                        terminal = selectedTerminal,
                                        pillar = resolvedPillar,
                                        destination = dest,
                                        preferences = ridePreferences,
                                        sharingPassengerCount = sharingCount,
                                        idempotencyKey = "req-${java.util.UUID.randomUUID()}"
                                    ) {
                                        bookingAttemptNonce++
                                        currentSubScreen = PassengerSubScreen.PAYMENT
                                    }
                                },
                                onProceedToVehicleDetails = {
                                    currentSubScreen = PassengerSubScreen.DRIVER_VEHICLE_DETAILS
                                },
                                onSwitchToSoloAlternative = {
                                    ridePreferences = ridePreferences.copy(rideType = RideOptionType.SOLO_RIDE)
                                    currentSubScreen = PassengerSubScreen.RIDE_MATCHING
                                },
                                onSwitchToSharedAlternative = {
                                    ridePreferences = ridePreferences.copy(rideType = RideOptionType.SHARED_POOL)
                                    currentSubScreen = PassengerSubScreen.RIDE_MATCHING
                                },
                                onBackClick = { currentSubScreen = PassengerSubScreen.RIDE_CATEGORY }
                            )
                        }

                        PassengerSubScreen.DRIVER_VEHICLE_DETAILS -> {
                            val selectedRide = passengerState.selectedMatchItem?.ride
                            val driverInfo = if (selectedRide != null) {
                                DriverVehicleInfo(
                                    driverName = selectedRide.driverName,
                                    rating = selectedRide.driverAverageRating ?: 4.8,
                                    vehicleModel = "${selectedRide.vehicleManufacturer} ${selectedRide.vehicleModel}",
                                    vehicleNumber = selectedRide.vehicleRegistrationNumber,
                                    vehicleTotalCapacity = selectedRide.allowedRideMitraCapacity + 1,
                                    allowedPassengerCapacity = selectedRide.allowedRideMitraCapacity
                                )
                            } else {
                                DriverVehicleInfo(
                                    driverName = "RideMitra Driver",
                                    rating = 4.8,
                                    vehicleModel = "Sedan",
                                    vehicleNumber = "N/A",
                                    vehicleTotalCapacity = 4,
                                    allowedPassengerCapacity = 3
                                )
                            }

                            var bookingIdempotencyKey by remember(selectedRide?.rideId, bookingAttemptNonce) {
                                mutableStateOf("bk-${java.util.UUID.randomUUID()}")
                            }
                            DriverVehicleDetailsScreen(
                                airport = selectedAirport,
                                pickupPillar = selectedRide?.pickupPillar ?: "${selectedTerminal.split(" ")[0]} Pillar",
                                driverInfo = driverInfo,
                                selectedRide = selectedRide,
                                fareEstimate = dynamicFare,
                                rideType = ridePreferences.rideType,
                                isBookingInProgress = passengerState.isCreatingBooking,
                                errorMessage = passengerState.errorMessage,
                                onProceedToFareBreakdown = {
                                    if (selectedRide == null || selectedRide.rideId <= 0L) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Please select an actual eligible ride first.")
                                        }
                                        return@DriverVehicleDetailsScreen
                                    }
                                    passengerViewModel.createPendingBooking(
                                        rideId = selectedRide.rideId,
                                        requestedSeats = ridePreferences.passengerCount,
                                        luggage = ridePreferences.luggage,
                                        rideType = ridePreferences.rideType,
                                        idempotencyKey = bookingIdempotencyKey
                                    ) {
                                        bookingAttemptNonce++
                                        currentSubScreen = PassengerSubScreen.PAYMENT
                                    }
                                },
                                onViewItemizedFare = {
                                    currentSubScreen = PassengerSubScreen.FARE_BREAKDOWN
                                },
                                onBackClick = { currentSubScreen = PassengerSubScreen.MATCHING_RESULTS }
                            )
                        }

                        PassengerSubScreen.FARE_BREAKDOWN -> {
                            val pending = passengerState.pendingBooking
                            val selectedRide = passengerState.selectedMatchItem?.ride
                            val effectiveFare = if (pending != null) {
                                FareEstimate(
                                    originalFare = pending.originalAmount,
                                    discountAmount = pending.discountAmount,
                                    finalEstimatedFare = pending.finalAmount,
                                    advanceDepositRequired = pending.advanceAmount,
                                    remainingBalancePayable = pending.remainingAmount,
                                    eligibleCancellationRefund = kotlin.math.round(pending.finalAmount * 5.0) / 100.0,
                                    routeDistanceKm = dynamicFare.routeDistanceKm,
                                    routeDurationMinutes = dynamicFare.routeDurationMinutes,
                                    isSolo = pending.rideOptionType == "SOLO_RIDE",
                                    baseFare = pending.unitFare,
                                    distanceCharge = 0.0,
                                    timeCharge = 0.0,
                                    airportTollFee = 0.0,
                                    isConfirmed = pending.status == "CONFIRMED",
                                    sharingPassengerCount = pending.seatsBooked,
                                    totalSharedTripFare = pending.finalAmount
                                )
                            } else {
                                dynamicFare
                            }
                            var fallbackBookingIdemKey by remember(selectedRide?.rideId, bookingAttemptNonce) {
                                mutableStateOf("bk-${java.util.UUID.randomUUID()}")
                            }
                            FareBreakdownScreen(
                                airport = selectedAirport,
                                destination = selectedDestination ?: allAirportDestinations[0],
                                rideType = ridePreferences.rideType,
                                fare = effectiveFare,
                                pendingBooking = pending,
                                isLoading = passengerState.isCreatingBooking,
                                errorMessage = passengerState.errorMessage,
                                onProceedToConfirmation = {
                                    if (pending != null) {
                                        currentSubScreen = PassengerSubScreen.PAYMENT
                                    } else if (selectedRide != null) {
                                        passengerViewModel.createPendingBooking(
                                            rideId = selectedRide.rideId,
                                            requestedSeats = ridePreferences.passengerCount,
                                            luggage = ridePreferences.luggage,
                                            rideType = ridePreferences.rideType,
                                            idempotencyKey = fallbackBookingIdemKey
                                        ) {
                                            bookingAttemptNonce++
                                            currentSubScreen = PassengerSubScreen.PAYMENT
                                        }
                                    } else {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Please select an actual eligible ride first.")
                                        }
                                    }
                                },
                                onBackClick = { currentSubScreen = PassengerSubScreen.DRIVER_VEHICLE_DETAILS }
                            )
                        }

                        PassengerSubScreen.PAYMENT -> {
                            val pending = passengerState.pendingBooking
                            val confirmed = passengerState.confirmedBooking
                            val pendingRequest = passengerState.activeRideRequest
                            val displayBooking = pending ?: confirmed
                            if (displayBooking != null) {
                                val paymentKey = remember(displayBooking.bookingId) { "pay-adv-${displayBooking.bookingId}" }
                                LaunchedEffect(displayBooking.bookingId) {
                                    if (displayBooking.status == "PENDING_PAYMENT") {
                                        passengerViewModel.initiateAdvancePaymentOrder(
                                            bookingId = displayBooking.bookingId,
                                            paymentIdempotencyKey = paymentKey
                                        )
                                    }
                                }
                                AdvancePaymentScreen(
                                    booking = displayBooking,
                                    payment = passengerState.initiatedPayment?.takeIf { it.bookingId == displayBooking.bookingId },
                                    isInitiating = passengerState.isInitiatingPayment,
                                    isVerifying = passengerState.isVerifyingPayment,
                                    failureMessage = passengerState.paymentFailureReason ?: passengerState.errorMessage,
                                    onPayTestAdvance = {
                                        passengerViewModel.verifyAdvancePayment(
                                            bookingId = displayBooking.bookingId,
                                            paymentIdempotencyKey = paymentKey
                                        ) {
                                            currentSubScreen = PassengerSubScreen.BOOKING_CONFIRMATION
                                        }
                                    },
                                    onSimulateFailure = {
                                        passengerViewModel.simulateFailedSandboxPayment(
                                            bookingId = displayBooking.bookingId,
                                            paymentIdempotencyKey = paymentKey
                                        )
                                    },
                                    onRetryInitiate = {
                                        passengerViewModel.initiateAdvancePaymentOrder(
                                            bookingId = displayBooking.bookingId,
                                            paymentIdempotencyKey = "pay-adv-${displayBooking.bookingId}-${System.currentTimeMillis()}"
                                        )
                                    },
                                    onCancelBooking = {
                                        passengerViewModel.cancelBooking(
                                            bookingId = displayBooking.bookingId,
                                            reason = "Passenger cancelled pending booking before advance payment."
                                        ) { result ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(result.message)
                                            }
                                        }
                                    },
                                    onPayLater = {
                                        currentTab = BottomNavItem.PassengerMyRides
                                        currentSubScreen = PassengerSubScreen.HOME
                                    },
                                    onSearchRides = {
                                        currentSubScreen = PassengerSubScreen.DESTINATION_SEARCH
                                    },
                                    onBackClick = {
                                        currentTab = BottomNavItem.PassengerMyRides
                                        currentSubScreen = PassengerSubScreen.HOME
                                    }
                                )
                            } else if (pendingRequest != null) {
                                val reqPayKey = remember(pendingRequest.rideRequestId) { "pay-req-${pendingRequest.rideRequestId}" }
                                LaunchedEffect(pendingRequest.rideRequestId) {
                                    if (pendingRequest.status == "DRIVER_ALLOCATION_PENDING" && !pendingRequest.advancePaid) {
                                        passengerViewModel.initiateRideRequestAdvanceOrder(
                                            requestId = pendingRequest.rideRequestId,
                                            paymentIdempotencyKey = reqPayKey
                                        )
                                    }
                                }
                                val syntheticSummary = com.ridemitra.app.data.remote.dto.BookingResponse(
                                    bookingId = pendingRequest.rideRequestId,
                                    bookingReference = pendingRequest.requestReference,
                                    rideId = pendingRequest.assignedRideId ?: 0L,
                                    passengerProfileId = pendingRequest.passengerProfileId,
                                    passengerName = pendingRequest.passengerName,
                                    rideOptionType = pendingRequest.rideOptionType,
                                    requestedSeats = pendingRequest.requestedSeats,
                                    seatsBooked = pendingRequest.requestedSeats,
                                    luggageBagsBooked = pendingRequest.requiredLuggageBags,
                                    unitFare = pendingRequest.unitFare,
                                    originalAmount = pendingRequest.originalAmount,
                                    discountCode = pendingRequest.discountCode,
                                    discountPercent = pendingRequest.discountPercent,
                                    discountAmount = pendingRequest.discountAmount,
                                    finalAmount = pendingRequest.finalAmount,
                                    advanceAmount = pendingRequest.advanceAmount,
                                    remainingAmount = pendingRequest.remainingAmount,
                                    paidAmount = pendingRequest.paidAmount,
                                    status = pendingRequest.status,
                                    paymentExpiresAt = pendingRequest.paymentExpiresAt,
                                    cancellationReason = pendingRequest.cancellationReason,
                                    sourceAirportCode = pendingRequest.sourceAirportCode,
                                    pickupTerminal = pendingRequest.pickupTerminal,
                                    pickupPillar = pendingRequest.pickupPillar,
                                    destinationName = pendingRequest.destinationName,
                                    destinationLocality = pendingRequest.destinationLocality,
                                    departureTime = pendingRequest.departureTime,
                                    driverName = pendingRequest.assignedDriverName ?: "Awaiting Driver Assignment",
                                    vehicleRegistrationNumber = pendingRequest.assignedVehicleRegistration ?: "Pending",
                                    vehicleCategory = pendingRequest.assignedVehicleCategory ?: "COMMERCIAL"
                                )
                                AdvancePaymentScreen(
                                    booking = syntheticSummary,
                                    payment = passengerState.initiatedPayment?.takeIf { it.rideRequestId == pendingRequest.rideRequestId },
                                    isInitiating = passengerState.isInitiatingPayment,
                                    isVerifying = passengerState.isVerifyingPayment,
                                    failureMessage = passengerState.paymentFailureReason ?: passengerState.errorMessage,
                                    isDriverAllocationRequest = true,
                                    onPayTestAdvance = {
                                        passengerViewModel.verifyRideRequestAdvancePayment(
                                            requestId = pendingRequest.rideRequestId,
                                            paymentIdempotencyKey = reqPayKey
                                        ) {
                                            currentSubScreen = PassengerSubScreen.RIDE_REQUEST_STATUS
                                        }
                                    },
                                    onSimulateFailure = {},
                                    onRetryInitiate = {
                                        passengerViewModel.initiateRideRequestAdvanceOrder(
                                            requestId = pendingRequest.rideRequestId,
                                            paymentIdempotencyKey = "pay-req-${pendingRequest.rideRequestId}-${System.currentTimeMillis()}"
                                        )
                                    },
                                    onCancelBooking = {
                                        passengerViewModel.cancelRideRequest(
                                            requestId = pendingRequest.rideRequestId,
                                            reason = "Passenger cancelled pending airport ride request."
                                        ) { result ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(result.message)
                                            }
                                            currentTab = BottomNavItem.PassengerMyRides
                                            currentSubScreen = PassengerSubScreen.HOME
                                        }
                                    },
                                    onPayLater = {
                                        currentTab = BottomNavItem.PassengerMyRides
                                        currentSubScreen = PassengerSubScreen.HOME
                                    },
                                    onSearchRides = {
                                        currentSubScreen = PassengerSubScreen.DESTINATION_SEARCH
                                    },
                                    onBackClick = {
                                        currentTab = BottomNavItem.PassengerMyRides
                                        currentSubScreen = PassengerSubScreen.HOME
                                    }
                                )
                            } else {
                                LaunchedEffect(currentSubScreen) {
                                    if (currentSubScreen == PassengerSubScreen.PAYMENT) {
                                        currentTab = BottomNavItem.PassengerMyRides
                                        currentSubScreen = PassengerSubScreen.HOME
                                    }
                                }
                            }
                        }

                        PassengerSubScreen.RIDE_REQUEST_STATUS -> {
                            val req = passengerState.activeRideRequest
                            if (req != null) {
                                RideRequestStatusScreen(
                                    rideRequest = req,
                                    refund = passengerState.refundsByRideRequestId[req.rideRequestId],
                                    isLoading = passengerState.isLoadingBookings,
                                    onRefreshStatus = { passengerViewModel.refreshRideRequestStatus(req.rideRequestId) },
                                    onPayAdvance = { currentSubScreen = PassengerSubScreen.PAYMENT },
                                    onCancelRequest = { reason ->
                                        passengerViewModel.cancelRideRequest(req.rideRequestId, reason) { result ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(result.message)
                                            }
                                        }
                                    },
                                    onViewMyRides = {
                                        currentSubScreen = PassengerSubScreen.HOME
                                        currentTab = BottomNavItem.PassengerMyRides
                                    },
                                    onBackHome = { currentSubScreen = PassengerSubScreen.HOME }
                                )
                            } else {
                                LaunchedEffect(currentSubScreen) {
                                    currentSubScreen = PassengerSubScreen.HOME
                                }
                            }
                        }

                        PassengerSubScreen.BOOKING_CONFIRMATION -> {
                            val bookingToShow = passengerState.confirmedBooking
                                ?.takeIf { it.status == "CONFIRMED" }
                                ?.toDomainRideBooking()
                            if (bookingToShow != null) {
                                BookingConfirmationScreen(
                                    booking = bookingToShow,
                                    onNavigateToHome = { currentSubScreen = PassengerSubScreen.HOME },
                                    onViewMyRides = {
                                        currentSubScreen = PassengerSubScreen.HOME
                                        currentTab = BottomNavItem.PassengerMyRides
                                    }
                                )
                            } else {
                                LaunchedEffect(currentSubScreen) {
                                    if (currentSubScreen == PassengerSubScreen.BOOKING_CONFIRMATION) {
                                        currentSubScreen = PassengerSubScreen.HOME
                                    }
                                }
                            }
                        }

                        PassengerSubScreen.RIDE_HISTORY -> {
                            RideHistoryScreen(
                                historyList = pastBookingsList,
                                onBackClick = { currentSubScreen = PassengerSubScreen.HOME }
                            )
                        }

                        PassengerSubScreen.NOTIFICATIONS -> {
                            PassengerNotificationsScreen(
                                onBackClick = { currentSubScreen = PassengerSubScreen.HOME }
                            )
                        }

                        PassengerSubScreen.SAFETY_SOS -> {
                            SafetySosScreen(
                                onBackClick = { currentSubScreen = PassengerSubScreen.HOME }
                            )
                        }

                        PassengerSubScreen.HOME -> Unit
                    }
                }
            } else {
                // Top-Level Bottom Navigation Tabs
                when (currentTab) {
                    is BottomNavItem.PassengerHome -> {
                        PassengerHomeScreen(
                            selectedAirport = selectedAirport,
                            selectedTerminal = selectedTerminal,
                            flightInfo = flightInfo,
                            activeBooking = activeBookingsList.firstOrNull { it.status == BookingStatus.CONFIRMED },
                            onSelectAirport = { currentSubScreen = PassengerSubScreen.AIRPORT_SELECTION },
                            onEnterFlightDetails = { currentSubScreen = PassengerSubScreen.FLIGHT_DETAILS },
                            onSearchDestination = { currentSubScreen = PassengerSubScreen.DESTINATION_SEARCH },
                            onOpenMapPicker = { currentSubScreen = PassengerSubScreen.MAP_PREVIEW },
                            onStartBookingFlow = { currentSubScreen = PassengerSubScreen.DESTINATION_SEARCH },
                            onOpenSafetySos = { currentSubScreen = PassengerSubScreen.SAFETY_SOS },
                            onOpenNotifications = { currentSubScreen = PassengerSubScreen.NOTIFICATIONS },
                            onSwitchRole = onNavigateBackToRole
                        )
                    }

                    is BottomNavItem.PassengerMyRides -> {
                        MyRidesScreen(
                            activeBookings = activeBookingsList,
                            allBackendBookings = passengerState.bookings,
                            refundsByBookingId = passengerState.refundsByBookingId,
                            rideRequests = passengerState.rideRequests,
                            refundsByRideRequestId = passengerState.refundsByRideRequestId,
                            isLoading = passengerState.isLoadingBookings,
                            onRefresh = { passengerViewModel.loadBookings() },
                            onPayPendingBooking = { bk ->
                                passengerViewModel.setPendingBookingForPayment(bk)
                                currentSubScreen = PassengerSubScreen.PAYMENT
                            },
                            onLoadRefund = { bookingId ->
                                passengerViewModel.loadRefundForBooking(bookingId)
                            },
                            onPayPendingRequest = { rr ->
                                passengerViewModel.setPendingRideRequestForPayment(rr)
                                currentSubScreen = PassengerSubScreen.PAYMENT
                            },
                            onViewRequestDetails = { rr ->
                                passengerViewModel.setPendingRideRequestForPayment(rr)
                                passengerViewModel.refreshRideRequestStatus(rr.rideRequestId)
                                currentSubScreen = PassengerSubScreen.RIDE_REQUEST_STATUS
                            },
                            onCancelRideRequest = { requestId, reason ->
                                passengerViewModel.cancelRideRequest(requestId, reason) { result ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(result.message)
                                    }
                                }
                            },
                            onLoadRequestRefund = { requestId ->
                                passengerViewModel.loadRefundForRideRequest(requestId)
                            },
                            onViewRideHistory = { currentSubScreen = PassengerSubScreen.RIDE_HISTORY },
                            onBookNewRide = { currentSubScreen = PassengerSubScreen.DESTINATION_SEARCH },
                            onRideCancelled = { bookingId ->
                                val numericId = bookingId.toLongOrNull()
                                if (numericId != null) {
                                    passengerViewModel.cancelBooking(
                                        bookingId = numericId,
                                        reason = "Cancelled by passenger via RideMitra app."
                                    ) { result ->
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                "${result.message} Refund: ₹${result.refund.refundAmount} (${result.refund.status})"
                                            )
                                        }
                                    }
                                }
                            }
                        )
                    }

                    is BottomNavItem.PassengerTrack -> {
                        PassengerTrackScreen(
                            activeBooking = activeBookingsList.firstOrNull { it.status == BookingStatus.CONFIRMED },
                            onBookNewRide = { currentSubScreen = PassengerSubScreen.DESTINATION_SEARCH }
                        )
                    }

                    is BottomNavItem.PassengerOffers -> {
                        OffersCouponsScreen(
                            onCouponApplied = { coupon ->
                                scope.launch {
                                    snackbarHostState.showSnackbar("Coupon ${coupon.code} applied: ${coupon.discountPercent}% Off")
                                }
                            }
                        )
                    }

                    is BottomNavItem.PassengerProfile -> {
                        val apiProfile = passengerState.profile
                        val uiProfile = if (apiProfile != null) {
                            UserProfile(
                                name = apiProfile.fullName,
                                phone = apiProfile.phoneNumber,
                                email = apiProfile.email,
                                rating = apiProfile.averageRating,
                                completedTripsCount = apiProfile.completedRidesCount,
                                isIdentityVerified = apiProfile.identityVerified
                            )
                        } else {
                            UserProfile()
                        }
                        PassengerProfileScreen(
                            userProfile = uiProfile,
                            onSwitchRole = onNavigateBackToRole,
                            onManageEmergencyContacts = { currentSubScreen = PassengerSubScreen.SAFETY_SOS },
                            onLogout = { authViewModel.logout(onNavigateBackToRole) }
                        )
                    }

                    else -> Unit
                }
            }
        }
    }
}
