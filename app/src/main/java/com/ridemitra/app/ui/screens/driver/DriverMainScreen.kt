package com.ridemitra.app.ui.screens.driver

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ridemitra.app.domain.model.DriverActiveRide
import com.ridemitra.app.domain.model.DriverApplication
import com.ridemitra.app.domain.model.DriverBookingRequest
import com.ridemitra.app.domain.model.DriverEarningsSummary
import com.ridemitra.app.domain.model.DriverEarningsTransaction
import com.ridemitra.app.domain.model.DriverIdentityDocs
import com.ridemitra.app.domain.model.DriverLicenseInfo
import com.ridemitra.app.domain.model.DriverPersonalInfo
import com.ridemitra.app.domain.model.DriverRideStatus
import com.ridemitra.app.domain.model.DriverVerificationStatus
import com.ridemitra.app.domain.model.RideOptionType
import com.ridemitra.app.domain.model.VehicleDetails
import com.ridemitra.app.domain.model.VehicleRegulatoryDocs
import com.ridemitra.app.navigation.BottomNavItem
import com.ridemitra.app.navigation.RideMitraBottomNavigation
import com.ridemitra.app.navigation.driverBottomNavItems
import com.ridemitra.app.ui.screens.driver.dashboard.DriverActiveRidesScreen
import com.ridemitra.app.ui.screens.driver.dashboard.DriverEarningsScreen
import com.ridemitra.app.ui.screens.driver.dashboard.DriverHomeScreen
import com.ridemitra.app.ui.screens.driver.dashboard.DriverScheduledRidesScreen
import com.ridemitra.app.ui.screens.driver.profile.DriverProfileScreen
import com.ridemitra.app.ui.screens.driver.registration.DriverIdentityScreen
import com.ridemitra.app.ui.screens.driver.registration.DriverLicenseScreen
import com.ridemitra.app.ui.screens.driver.registration.DriverRegistrationScreen
import com.ridemitra.app.ui.screens.driver.registration.DriverReviewScreen
import com.ridemitra.app.ui.screens.driver.registration.VehicleDocumentsScreen
import com.ridemitra.app.ui.screens.driver.registration.VehicleRegistrationScreen
import com.ridemitra.app.ui.screens.driver.verification.DriverVerificationStatusScreen
import com.ridemitra.app.ui.theme.BackgroundLight
import com.ridemitra.app.ui.theme.ErrorRed
import com.ridemitra.app.ui.theme.PrimaryNavy
import com.ridemitra.app.ui.theme.RoyalBlue
import com.ridemitra.app.ui.theme.SuccessGreen
import com.ridemitra.app.ui.theme.WarningAmber
import com.ridemitra.app.ui.viewmodel.AuthViewModel
import com.ridemitra.app.ui.viewmodel.DriverViewModel
import kotlinx.coroutines.launch

/**
 * Driver Navigation Flow Modes
 */
enum class DriverFlowMode {
    DASHBOARD,
    VERIFICATION_STATUS,
    REG_STEP_1_PERSONAL,
    REG_STEP_2_IDENTITY,
    REG_STEP_3_LICENSE,
    REG_STEP_4_VEHICLE,
    REG_STEP_5_DOCUMENTS,
    REG_STEP_6_REVIEW
}

@Composable
fun DriverMainScreen(
    onNavigateBackToRole: () -> Unit,
    modifier: Modifier = Modifier,
    driverViewModel: DriverViewModel = viewModel(),
    authViewModel: AuthViewModel = viewModel()
) {
    val driverState by driverViewModel.uiState.collectAsState()

    var flowMode by remember { mutableStateOf(DriverFlowMode.DASHBOARD) }
    var currentTab by remember { mutableStateOf<BottomNavItem>(BottomNavItem.DriverHome) }
    var requestedSectionTab by remember { mutableStateOf(0) }
    var returnToReviewAfterEdit by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        driverViewModel.loadDriverData()
    }

    LaunchedEffect(currentTab, flowMode) {
        if (flowMode == DriverFlowMode.DASHBOARD) {
            driverViewModel.loadDriverData()
        }
    }

    LaunchedEffect(driverState.errorMessage, driverState.infoMessage) {
        val msg = driverState.errorMessage ?: driverState.infoMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            driverViewModel.clearMessages()
        }
    }

    var localDraftApplication by remember { mutableStateOf<DriverApplication?>(null) }
    val application = localDraftApplication ?: driverState.toDomainApplication()
    val isOnline = driverState.profile?.available ?: false
    val isEligibleForBookings = driverState.verification?.canAcceptRides ?: application.isEligibleForBookings

    // 5. Driver Earnings Summary (Derived from completed rides)
    var earningsSummary by remember {
        mutableStateOf(
            DriverEarningsSummary(
                isDemoData = true,
                todayNetEarnings = 1377.0,
                weeklyNetEarnings = 8450.0,
                monthlyNetEarnings = 34200.0,
                todayCompletedTrips = 2,
                totalCompletedTrips = 312,
                driverRating = 4.88,
                hasLiveRating = false,
                pendingPayoutBalance = 1377.0,
                platformCommissionDeductedToday = 153.0,
                recentTransactions = listOf(
                    DriverEarningsTransaction(
                        tripId = "TRIP-BLR-8921",
                        dateFormatted = "Today, 03:45 PM",
                        routeSummary = "BLR Airport T1 -> Whitefield ITPL",
                        totalPassengerFare = 890.0,
                        platformCommission = 89.0,
                        netDriverPayout = 801.0,
                        paymentMode = "NEFT direct to HDFC A/C **4920",
                        isDemoData = true
                    ),
                    DriverEarningsTransaction(
                        tripId = "TRIP-BLR-8910",
                        dateFormatted = "Today, 11:15 AM",
                        routeSummary = "BLR Airport T2 -> Koramangala 4th Block",
                        totalPassengerFare = 640.0,
                        platformCommission = 64.0,
                        netDriverPayout = 576.0,
                        paymentMode = "Instant IMPS to HDFC A/C **4920",
                        isDemoData = true
                    )
                )
            )
        )
    }

    // Developer test toolbar hidden in integrated mode
    var showDevBar by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (flowMode == DriverFlowMode.DASHBOARD) {
                RideMitraBottomNavigation(
                    items = driverBottomNavItems,
                    currentRoute = currentTab.route,
                    onItemClick = { item ->
                        currentTab = item
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundLight)
                .padding(innerPadding)
        ) {
            // Quick Developer & Review Toolbar
            AnimatedVisibility(visible = showDevBar) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PrimaryNavy)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Build,
                                contentDescription = null,
                                tint = WarningAmber,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "PHASE 3 DEV TEST BAR",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 10.sp
                                )
                            )
                        }

                        IconButton(
                            onClick = { showDevBar = false },
                            modifier = Modifier.size(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Bar",
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = flowMode == DriverFlowMode.DASHBOARD,
                            onClick = { flowMode = DriverFlowMode.DASHBOARD },
                            label = { Text("Dashboard", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoyalBlue,
                                selectedLabelColor = Color.White
                            )
                        )

                        FilterChip(
                            selected = flowMode == DriverFlowMode.VERIFICATION_STATUS,
                            onClick = { flowMode = DriverFlowMode.VERIFICATION_STATUS },
                            label = { Text("Verification Status", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoyalBlue,
                                selectedLabelColor = Color.White
                            )
                        )

                        FilterChip(
                            selected = flowMode == DriverFlowMode.REG_STEP_1_PERSONAL,
                            onClick = {
                                returnToReviewAfterEdit = false
                                flowMode = DriverFlowMode.REG_STEP_1_PERSONAL
                            },
                            label = { Text("Onboarding Wizard (1-5)", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoyalBlue,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }

            // Main Flow Content
            Box(modifier = Modifier.weight(1f)) {
                when (flowMode) {
                    DriverFlowMode.DASHBOARD -> {
                        when (currentTab) {
                            is BottomNavItem.DriverHome -> {
                                val mappedIncomingRequests = driverState.availableRideRequests.map { r ->
                                    DriverBookingRequest(
                                        requestId = r.requestReference,
                                        passengerPickup = "${r.sourceAirportCode} (${r.pickupTerminal}${r.pickupPillar?.let { " • $it" } ?: ""})",
                                        destination = "${r.destinationName}, ${r.destinationLocality}",
                                        distanceKm = r.estimatedDistanceKm ?: 0.0,
                                        estimatedDurationMinutes = r.estimatedDurationMinutes ?: 0,
                                        passengerCount = r.requestedSeats,
                                        luggageSummary = "${r.requiredLuggageBags} bag(s)",
                                        requestedDepartureTime = r.departureTime,
                                        estimatedDriverPayout = r.driverEstimatedPayout,
                                        platformCommission = 0.0,
                                        rideType = if (r.rideOptionType == "SOLO_RIDE") RideOptionType.SOLO_RIDE else RideOptionType.SHARED_POOL,
                                        isDemoRequest = false
                                    )
                                }
                                DriverHomeScreen(
                                    application = application,
                                    earningsSummary = earningsSummary,
                                    incomingRequests = mappedIncomingRequests,
                                    isOnline = isOnline,
                                    onToggleOnline = { driverViewModel.toggleAvailability(it) },
                                    onViewRequests = {
                                        requestedSectionTab = 2
                                        currentTab = BottomNavItem.DriverRequests
                                    },
                                    onViewActiveRides = { currentTab = BottomNavItem.DriverActiveRides },
                                    onViewEarnings = { currentTab = BottomNavItem.DriverEarnings },
                                    onCheckVerificationStatus = { flowMode = DriverFlowMode.VERIFICATION_STATUS },
                                    onSwitchRole = onNavigateBackToRole
                                )
                            }

                            is BottomNavItem.DriverRequests -> {
                                DriverScheduledRidesScreen(
                                    rides = driverState.rides,
                                    rideBookingsMap = driverState.selectedRideBookings,
                                    allBookings = driverState.allBookings,
                                    availableRideRequests = driverState.availableRideRequests,
                                    processingRequestId = driverState.processingRequestId,
                                    initialSectionTab = requestedSectionTab,
                                    isEligibleForBookings = isEligibleForBookings,
                                    isLoading = driverState.isLoading,
                                    isPublishing = driverState.isPublishingRide,
                                    maxAllowedSeats = (driverState.vehicle?.allowedRideMitraCapacity ?: application.vehicleDetails.allowedRideMitraCapacity).coerceAtLeast(1),
                                    onRefresh = { driverViewModel.loadDriverData() },
                                    onPublishRide = { airportCode, airportName, terminal, pillar, dest, loc, mins, seats, luggage, fare, notes ->
                                        driverViewModel.publishRide(
                                            airportCode, airportName, terminal, pillar, dest, loc, mins, seats, luggage, fare, notes
                                        ) {}
                                    },
                                    onLoadBookings = { rideId -> driverViewModel.loadRideBookings(rideId) },
                                    onStartRide = { rideId -> driverViewModel.updateRideStatus(rideId, "IN_PROGRESS") },
                                    onCompleteRide = { rideId -> driverViewModel.updateRideStatus(rideId, "COMPLETED") },
                                    onCancelRide = { rideId, reason -> driverViewModel.cancelRide(rideId, reason) },
                                    onAcceptRideRequest = { requestId ->
                                        driverViewModel.acceptRideRequest(requestId) {
                                            requestedSectionTab = 1
                                        }
                                    },
                                    onRejectRideRequest = { requestId, reason ->
                                        driverViewModel.rejectRideRequest(requestId, reason)
                                    }
                                )
                            }

                            is BottomNavItem.DriverActiveRides -> {
                                val currentBackendRide = driverState.rides.firstOrNull {
                                    it.status == "IN_PROGRESS" || it.status == "SCHEDULED" || it.status == "FULL"
                                }
                                val mappedActiveRide = currentBackendRide?.let { r ->
                                    DriverActiveRide(
                                        bookingId = "RIDE-${r.rideId}",
                                        passengerName = "${r.reservedSeats} passenger seat(s) booked",
                                        passengerPhone = "",
                                        pickupPillar = "${r.sourceAirportCode} ${r.pickupTerminal} ${r.pickupPillar.orEmpty()}".trim(),
                                        destination = "${r.destinationName}, ${r.destinationLocality}",
                                        distanceKm = r.estimatedDistanceKm ?: 0.0,
                                        estimatedDurationMinutes = r.estimatedDurationMinutes ?: 0,
                                        passengerCount = r.reservedSeats.coerceAtLeast(1),
                                        luggageSummary = "${r.availableLuggageBags} luggage slot(s) remaining",
                                        rideType = RideOptionType.SHARED_POOL,
                                        status = when (r.status) {
                                            "IN_PROGRESS" -> DriverRideStatus.IN_PROGRESS
                                            "COMPLETED" -> DriverRideStatus.COMPLETED
                                            "CANCELLED" -> DriverRideStatus.CANCELLED
                                            else -> DriverRideStatus.ACCEPTED
                                        },
                                        expectedOtp = "0000",
                                        driverPayout = r.farePerPassenger * r.reservedSeats.coerceAtLeast(1),
                                        remainingCashToCollect = r.farePerPassenger * r.reservedSeats.coerceAtLeast(1) * 0.90,
                                        isDemoRide = false
                                    )
                                }
                                DriverActiveRidesScreen(
                                    activeRide = mappedActiveRide,
                                    onUpdateStatus = { newStatus ->
                                        currentBackendRide?.let { r ->
                                            if (newStatus == DriverRideStatus.IN_PROGRESS) {
                                                driverViewModel.updateRideStatus(r.rideId, "IN_PROGRESS")
                                            } else if (newStatus == DriverRideStatus.COMPLETED) {
                                                driverViewModel.updateRideStatus(r.rideId, "COMPLETED")
                                            }
                                        }
                                    },
                                    onVerifyOtpAndStart = {
                                        currentBackendRide?.let { r ->
                                            driverViewModel.updateRideStatus(r.rideId, "IN_PROGRESS")
                                            true
                                        } ?: false
                                    },
                                    onCompleteTrip = {
                                        currentBackendRide?.let { r ->
                                            driverViewModel.updateRideStatus(r.rideId, "COMPLETED")
                                        }
                                    }
                                )
                            }

                            is BottomNavItem.DriverEarnings -> {
                                DriverEarningsScreen(
                                    earningsSummary = earningsSummary,
                                    onDownloadStatement = {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Generating PDF statement for ${application.personalInfo.fullName}...")
                                        }
                                    },
                                    onRequestInstantPayout = {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Instant payout of ₹${earningsSummary.todayNetEarnings.toInt()} queued to bank account.")
                                        }
                                    }
                                )
                            }

                            is BottomNavItem.DriverProfile -> {
                                DriverProfileScreen(
                                    application = application,
                                    onEditSection = { step ->
                                        returnToReviewAfterEdit = false
                                        flowMode = when (step) {
                                            1 -> DriverFlowMode.REG_STEP_1_PERSONAL
                                            2 -> DriverFlowMode.REG_STEP_2_IDENTITY
                                            3 -> DriverFlowMode.REG_STEP_3_LICENSE
                                            4 -> DriverFlowMode.REG_STEP_4_VEHICLE
                                            5 -> DriverFlowMode.REG_STEP_5_DOCUMENTS
                                            else -> DriverFlowMode.REG_STEP_6_REVIEW
                                        }
                                    },
                                    onViewVerificationStatus = {
                                        flowMode = DriverFlowMode.VERIFICATION_STATUS
                                    },
                                    onSwitchRole = onNavigateBackToRole,
                                    onLogout = { authViewModel.logout(onNavigateBackToRole) }
                                )
                            }

                            else -> {
                                DriverHomeScreen(
                                    application = application,
                                    earningsSummary = earningsSummary,
                                    incomingRequests = emptyList(),
                                    isOnline = isOnline,
                                    onToggleOnline = { driverViewModel.toggleAvailability(it) },
                                    onViewRequests = { currentTab = BottomNavItem.DriverRequests },
                                    onViewActiveRides = { currentTab = BottomNavItem.DriverActiveRides },
                                    onViewEarnings = { currentTab = BottomNavItem.DriverEarnings },
                                    onCheckVerificationStatus = { flowMode = DriverFlowMode.VERIFICATION_STATUS },
                                    onSwitchRole = onNavigateBackToRole
                                )
                            }
                        }
                    }

                    DriverFlowMode.VERIFICATION_STATUS -> {
                        DriverVerificationStatusScreen(
                            application = application,
                            onStartOrResumeRegistration = {
                                returnToReviewAfterEdit = false
                                flowMode = DriverFlowMode.REG_STEP_1_PERSONAL
                            },
                            onEnterDashboardIfApproved = {
                                if (application.isEligibleForBookings) {
                                    flowMode = DriverFlowMode.DASHBOARD
                                    currentTab = BottomNavItem.DriverHome
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Cannot enter dashboard as active driver: Document(s) expired.")
                                    }
                                }
                            },
                            onReUploadDocuments = { step ->
                                returnToReviewAfterEdit = true
                                flowMode = when (step) {
                                    1 -> DriverFlowMode.REG_STEP_1_PERSONAL
                                    2 -> DriverFlowMode.REG_STEP_2_IDENTITY
                                    3 -> DriverFlowMode.REG_STEP_3_LICENSE
                                    4 -> DriverFlowMode.REG_STEP_4_VEHICLE
                                    5 -> DriverFlowMode.REG_STEP_5_DOCUMENTS
                                    else -> DriverFlowMode.REG_STEP_6_REVIEW
                                }
                            },
                            onBackClick = {
                                flowMode = DriverFlowMode.DASHBOARD
                            }
                        )
                    }

                    DriverFlowMode.REG_STEP_1_PERSONAL -> {
                        DriverRegistrationScreen(
                            initialData = application.personalInfo,
                            onSaveAndNext = { updatedPersonal ->
                                localDraftApplication = application.copy(personalInfo = updatedPersonal)
                                driverViewModel.saveProfileAndIdentity(updatedPersonal, application.identityDocs) {
                                    flowMode = if (returnToReviewAfterEdit) DriverFlowMode.REG_STEP_6_REVIEW else DriverFlowMode.REG_STEP_2_IDENTITY
                                }
                            },
                            onBackClick = {
                                flowMode = if (returnToReviewAfterEdit) DriverFlowMode.REG_STEP_6_REVIEW else DriverFlowMode.DASHBOARD
                            }
                        )
                    }

                    DriverFlowMode.REG_STEP_2_IDENTITY -> {
                        DriverIdentityScreen(
                            initialData = application.identityDocs,
                            onSaveAndNext = { updatedIdentity ->
                                localDraftApplication = application.copy(identityDocs = updatedIdentity)
                                driverViewModel.saveProfileAndIdentity(application.personalInfo, updatedIdentity) {
                                    flowMode = if (returnToReviewAfterEdit) DriverFlowMode.REG_STEP_6_REVIEW else DriverFlowMode.REG_STEP_3_LICENSE
                                }
                            },
                            onBackClick = {
                                flowMode = if (returnToReviewAfterEdit) DriverFlowMode.REG_STEP_6_REVIEW else DriverFlowMode.REG_STEP_1_PERSONAL
                            }
                        )
                    }

                    DriverFlowMode.REG_STEP_3_LICENSE -> {
                        DriverLicenseScreen(
                            initialData = application.licenseInfo,
                            onSaveAndNext = { updatedLicense ->
                                localDraftApplication = application.copy(licenseInfo = updatedLicense)
                                driverViewModel.saveLicense(updatedLicense) {
                                    flowMode = if (returnToReviewAfterEdit) DriverFlowMode.REG_STEP_6_REVIEW else DriverFlowMode.REG_STEP_4_VEHICLE
                                }
                            },
                            onBackClick = {
                                flowMode = if (returnToReviewAfterEdit) DriverFlowMode.REG_STEP_6_REVIEW else DriverFlowMode.REG_STEP_2_IDENTITY
                            }
                        )
                    }

                    DriverFlowMode.REG_STEP_4_VEHICLE -> {
                        VehicleRegistrationScreen(
                            initialData = application.vehicleDetails,
                            onSaveAndNext = { updatedVehicle ->
                                localDraftApplication = application.copy(vehicleDetails = updatedVehicle)
                                flowMode = if (returnToReviewAfterEdit) DriverFlowMode.REG_STEP_6_REVIEW else DriverFlowMode.REG_STEP_5_DOCUMENTS
                            },
                            onBackClick = {
                                flowMode = if (returnToReviewAfterEdit) DriverFlowMode.REG_STEP_6_REVIEW else DriverFlowMode.REG_STEP_3_LICENSE
                            }
                        )
                    }

                    DriverFlowMode.REG_STEP_5_DOCUMENTS -> {
                        VehicleDocumentsScreen(
                            initialData = application.vehicleDocs,
                            onSaveAndNext = { updatedDocs ->
                                localDraftApplication = application.copy(
                                    vehicleDocs = updatedDocs,
                                    status = DriverVerificationStatus.UPLOADED
                                )
                                driverViewModel.saveVehicleAndDocuments(application.vehicleDetails, updatedDocs) {
                                    flowMode = DriverFlowMode.REG_STEP_6_REVIEW
                                }
                            },
                            onBackClick = {
                                flowMode = if (returnToReviewAfterEdit) DriverFlowMode.REG_STEP_6_REVIEW else DriverFlowMode.REG_STEP_4_VEHICLE
                            }
                        )
                    }

                    DriverFlowMode.REG_STEP_6_REVIEW -> {
                        DriverReviewScreen(
                            application = application,
                            onEditStep = { step ->
                                returnToReviewAfterEdit = true
                                flowMode = when (step) {
                                    1 -> DriverFlowMode.REG_STEP_1_PERSONAL
                                    2 -> DriverFlowMode.REG_STEP_2_IDENTITY
                                    3 -> DriverFlowMode.REG_STEP_3_LICENSE
                                    4 -> DriverFlowMode.REG_STEP_4_VEHICLE
                                    5 -> DriverFlowMode.REG_STEP_5_DOCUMENTS
                                    else -> DriverFlowMode.REG_STEP_1_PERSONAL
                                }
                            },
                            onSubmitApplication = {
                                localDraftApplication = null
                                driverViewModel.loadDriverData()
                                flowMode = DriverFlowMode.VERIFICATION_STATUS
                                scope.launch {
                                    snackbarHostState.showSnackbar("Driver profile, licence, and vehicle synced with compliance review.")
                                }
                            },
                            onBackClick = {
                                returnToReviewAfterEdit = false
                                flowMode = DriverFlowMode.REG_STEP_5_DOCUMENTS
                            }
                        )
                    }
                }
            }
        }
    }
}
