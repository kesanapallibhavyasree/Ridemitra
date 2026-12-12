package com.ridemitra.app.ui.screens.driver.dashboard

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridemitra.app.data.remote.dto.DriverAvailableRequestResponse
import com.ridemitra.app.data.remote.dto.DriverBookingSummaryResponse
import com.ridemitra.app.data.remote.dto.DriverRideResponse
import com.ridemitra.app.domain.model.FareEstimate
import com.ridemitra.app.ui.components.BadgeVariant
import com.ridemitra.app.ui.components.RideMitraButton
import com.ridemitra.app.ui.components.RideMitraCard
import com.ridemitra.app.ui.components.RideMitraHeader
import com.ridemitra.app.ui.components.StatusBadge
import com.ridemitra.app.ui.theme.BackgroundLight
import com.ridemitra.app.ui.theme.BorderLight
import com.ridemitra.app.ui.theme.ErrorRed
import com.ridemitra.app.ui.theme.PrimaryGradient
import com.ridemitra.app.ui.theme.PrimaryNavy
import com.ridemitra.app.ui.theme.RoyalBlue
import com.ridemitra.app.ui.theme.SuccessGreen
import com.ridemitra.app.ui.theme.TextSecondary
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Scheduled-ride management screen connected to Spring Boot DriverRideController and DriverBookingController.
 */
@Composable
fun DriverScheduledRidesScreen(
    rides: List<DriverRideResponse>,
    rideBookingsMap: Map<Long, List<DriverBookingSummaryResponse>>,
    allBookings: List<DriverBookingSummaryResponse> = emptyList(),
    availableRideRequests: List<DriverAvailableRequestResponse> = emptyList(),
    processingRequestId: Long? = null,
    initialSectionTab: Int = 0,
    isEligibleForBookings: Boolean,
    isLoading: Boolean,
    isPublishing: Boolean,
    maxAllowedSeats: Int,
    onRefresh: () -> Unit,
    onPublishRide: (
        airportCode: String,
        airportName: String,
        terminal: String,
        pillar: String?,
        destinationName: String,
        destinationLocality: String,
        departureMinutes: Long,
        seats: Int,
        luggage: Int,
        fare: Double,
        notes: String?
    ) -> Unit,
    onLoadBookings: (Long) -> Unit,
    onStartRide: (Long) -> Unit,
    onCompleteRide: (Long) -> Unit,
    onCancelRide: (Long, String) -> Unit,
    onAcceptRideRequest: (Long) -> Unit = {},
    onRejectRideRequest: (Long, String?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var showPublishDialog by remember { mutableStateOf(false) }
    var cancelTargetRideId by remember { mutableStateOf<Long?>(null) }
    var cancelReason by remember { mutableStateOf("") }
    var selectedSectionTab by remember(initialSectionTab) { mutableStateOf(initialSectionTab) } // 0 = My Rides, 1 = Bookings, 2 = Ride Requests
    var bookingStatusFilter by remember { mutableStateOf("ALL") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        RideMitraHeader(
            title = "Rides, Bookings & Requests",
            subtitle = "${rides.size} ride(s) • ${allBookings.size} booking(s) • ${availableRideRequests.size} request(s)",
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PrimaryNavy)
                }
            }
        )

        TabRow(selectedTabIndex = selectedSectionTab) {
            Tab(
                selected = selectedSectionTab == 0,
                onClick = { selectedSectionTab = 0 },
                text = { Text("My Rides (${rides.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
            )
            Tab(
                selected = selectedSectionTab == 1,
                onClick = {
                    selectedSectionTab = 1
                    onRefresh()
                },
                text = { Text("Bookings (${allBookings.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
            )
            Tab(
                selected = selectedSectionTab == 2,
                onClick = {
                    selectedSectionTab = 2
                    onRefresh()
                },
                text = { Text("Ride Requests (${availableRideRequests.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
            )
        }

        if (selectedSectionTab == 2) {
            if (!isEligibleForBookings) {
                RideMitraCard(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    backgroundColor = Color(0xFFFEF2F2),
                    borderColor = Color(0xFFFECACA),
                    elevation = 1.dp
                ) {
                    Text(
                        text = "Dispatch Ineligible: Admin approval and valid non-expired licence & vehicle documents are required before accepting passenger ride requests.",
                        style = MaterialTheme.typography.bodySmall.copy(color = ErrorRed, fontWeight = FontWeight.Medium)
                    )
                }
            }
            if (isLoading && availableRideRequests.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryNavy)
                }
            } else if (availableRideRequests.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No open passenger ride requests right now.",
                            style = MaterialTheme.typography.titleSmall.copy(color = PrimaryNavy, fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Eligible advance-paid passenger airport requests matching your vehicle capacity will appear here.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(availableRideRequests, key = { it.rideRequestId }) { req ->
                        val depIst = try {
                            DateTimeFormatter.ofPattern("dd MMM, hh:mm a 'IST'")
                                .withZone(ZoneId.of("Asia/Kolkata"))
                                .format(Instant.parse(req.departureTime))
                        } catch (_: Exception) {
                            req.departureTime
                        }
                        val isBusy = processingRequestId == req.rideRequestId
                        RideMitraCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = RoyalBlue.copy(alpha = 0.4f),
                            elevation = 3.dp
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${req.requestReference} • ${req.rideOptionType}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = RoyalBlue, fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = "${req.sourceAirportCode} (${req.pickupTerminal}${req.pickupPillar?.let { " • $it" } ?: ""}) → ${req.destinationName}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                        )
                                        Text(
                                            text = "${req.destinationLocality} • Departure: $depIst",
                                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                        )
                                    }
                                    StatusBadge(
                                        text = "${req.matchQualityLabel ?: "ELIGIBLE"} (${req.matchScore.toInt()}%)",
                                        variant = BadgeVariant.TEAL
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider(color = BorderLight)
                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "Passenger: ${req.passengerName} • ${req.requestedSeats} seat(s) • ${req.requiredLuggageBags} bag(s)",
                                    style = MaterialTheme.typography.bodySmall.copy(color = PrimaryNavy, fontWeight = FontWeight.Medium)
                                )
                                Text(
                                    text = "Est. Fare: ${FareEstimate.formatCurrency(req.estimatedTotalFare)} • Payout: ${FareEstimate.formatCurrency(req.driverEstimatedPayout)} • 10% Advance: ${if (req.advancePaid) "PAID" else "PENDING"}",
                                    style = MaterialTheme.typography.bodySmall.copy(color = SuccessGreen, fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = "Status: ${req.status} • Remaining 90%: ${FareEstimate.formatCurrency(req.remainingAmount)}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onRejectRideRequest(req.rideRequestId, "Unavailable for requested schedule.") },
                                        enabled = !isBusy && processingRequestId == null,
                                        modifier = Modifier.weight(0.8f)
                                    ) {
                                        Text("Reject", color = ErrorRed)
                                    }
                                    Button(
                                        onClick = {
                                            onAcceptRideRequest(req.rideRequestId)
                                            selectedSectionTab = 1
                                        },
                                        enabled = isEligibleForBookings && req.advancePaid && !isBusy && processingRequestId == null,
                                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                        modifier = Modifier.weight(1.2f)
                                    ) {
                                        if (isBusy) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                modifier = Modifier.height(16.dp).width(16.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Text("Accept Request", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
            return
        }

        if (selectedSectionTab == 1) {
            val filters = listOf(
                "ALL" to "All",
                "CONFIRMED" to "Confirmed",
                "PENDING_PAYMENT" to "Pending Payment",
                "COMPLETED" to "Completed",
                "CANCELLED" to "Cancelled"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEach { (key, label) ->
                    FilterChip(
                        selected = bookingStatusFilter == key,
                        onClick = { bookingStatusFilter = key },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }

            val filteredBookings = remember(allBookings, bookingStatusFilter) {
                when (bookingStatusFilter) {
                    "ALL" -> allBookings
                    "CANCELLED" -> allBookings.filter { it.status == "CANCELLED" || it.status == "EXPIRED" }
                    else -> allBookings.filter { it.status == bookingStatusFilter }
                }
            }

            if (isLoading && filteredBookings.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryNavy)
                }
            } else if (filteredBookings.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No passenger bookings in this category yet.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredBookings, key = { it.bookingId }) { bk ->
                        val depFormatted = try {
                            DateTimeFormatter.ofPattern("dd MMM, hh:mm a 'IST'")
                                .withZone(ZoneId.of("Asia/Kolkata"))
                                .format(Instant.parse(bk.departureTime))
                        } catch (_: Exception) {
                            bk.departureTime
                        }
                        val isConfirmed = bk.status == "CONFIRMED"
                        val isPending = bk.status == "PENDING_PAYMENT"
                        RideMitraCard(modifier = Modifier.fillMaxWidth(), elevation = 2.dp) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${bk.bookingReference} • Ride #${bk.rideId}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = RoyalBlue, fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = bk.passengerName,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                        )
                                        if (isConfirmed && !bk.passengerPhone.isNullOrBlank()) {
                                            Text(
                                                text = "Contact: ${bk.passengerPhone}",
                                                style = MaterialTheme.typography.bodySmall.copy(color = SuccessGreen, fontWeight = FontWeight.SemiBold)
                                            )
                                        }
                                    }
                                    StatusBadge(
                                        text = if (isPending) "AWAITING PAYMENT" else bk.status,
                                        variant = when {
                                            isConfirmed || bk.status == "COMPLETED" -> BadgeVariant.SUCCESS
                                            isPending -> BadgeVariant.WARNING
                                            else -> BadgeVariant.NEUTRAL
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider(color = BorderLight)
                                Spacer(modifier = Modifier.height(8.dp))

                                if (bk.sourceAirportCode.isNotBlank()) {
                                    Text(
                                        text = "${bk.sourceAirportCode} (${bk.pickupTerminal}${bk.pickupPillar?.let { " • $it" } ?: ""}) → ${bk.destinationName}, ${bk.destinationLocality}",
                                        style = MaterialTheme.typography.bodySmall.copy(color = PrimaryNavy, fontWeight = FontWeight.Medium)
                                    )
                                    Text(
                                        text = "Departure: $depFormatted",
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                    )
                                }
                                Text(
                                    text = "${bk.rideOptionType} • ${bk.requestedSeats} passenger(s) (${bk.seatsBooked} seat(s) reserved) • ${bk.luggageBagsBooked} bag(s)",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                )
                                val driverRemaining = (bk.finalAmount - bk.paidAmount).coerceAtLeast(0.0)
                                Text(
                                    text = "Total: ${FareEstimate.formatCurrency(bk.finalAmount)} • Paid: ${FareEstimate.formatCurrency(bk.paidAmount)} • Remaining: ${FareEstimate.formatCurrency(driverRemaining)}",
                                    style = MaterialTheme.typography.bodySmall.copy(color = PrimaryNavy, fontWeight = FontWeight.SemiBold)
                                )
                                if (isPending) {
                                    Text(
                                        text = "Awaiting 10% advance payment (${FareEstimate.formatCurrency(bk.advanceAmount)}) — not yet a confirmed passenger.",
                                        style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB45309))
                                    )
                                }
                                bk.cancellationReason?.let { reason ->
                                    Text(
                                        text = "Note: $reason",
                                        style = MaterialTheme.typography.labelSmall.copy(color = ErrorRed)
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
            return
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            if (!isEligibleForBookings) {
                RideMitraCard(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    backgroundColor = Color(0xFFFEF2F2),
                    borderColor = Color(0xFFFECACA),
                    elevation = 1.dp
                ) {
                    Text(
                        text = "Driver verification or vehicle documents are incomplete/expired. Complete approval before publishing rides.",
                        style = MaterialTheme.typography.bodySmall.copy(color = ErrorRed, fontWeight = FontWeight.Medium)
                    )
                }
            } else {
                RideMitraButton(
                    text = "Publish New Airport Ride",
                    onClick = { showPublishDialog = true },
                    gradient = PrimaryGradient,
                    trailingIcon = Icons.Default.Add
                )
            }
        }

        if (isLoading && rides.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PrimaryNavy)
            }
        } else if (rides.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No scheduled rides yet. Publish an airport ride to start receiving passenger bookings.",
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(rides, key = { it.rideId }) { ride ->
                    val bookings = rideBookingsMap[ride.rideId]
                    RideMitraCard(modifier = Modifier.fillMaxWidth(), elevation = 2.dp) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${ride.sourceAirportCode} (${ride.pickupTerminal}) → ${ride.destinationName}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryNavy
                                        )
                                    )
                                    Text(
                                        text = "${ride.destinationLocality} • ${ride.vehicleRegistrationNumber}",
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                    )
                                }
                                StatusBadge(
                                    text = ride.status,
                                    variant = when (ride.status) {
                                        "SCHEDULED", "COMPLETED" -> BadgeVariant.SUCCESS
                                        "IN_PROGRESS", "FULL" -> BadgeVariant.ROYAL
                                        "CANCELLED", "EXPIRED" -> BadgeVariant.WARNING
                                        else -> BadgeVariant.NEUTRAL
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider(color = BorderLight)
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Seats: ${ride.availableSeats}/${ride.totalOfferedSeats} free • Bags: ${ride.availableLuggageBags}",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                )
                                Text(
                                    text = "₹${ride.farePerPassenger.toInt()}/seat",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = RoyalBlue
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onLoadBookings(ride.rideId) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Group, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Bookings", fontSize = 12.sp)
                                }
                                if (ride.status == "SCHEDULED" || ride.status == "FULL") {
                                    Button(
                                        onClick = { onStartRide(ride.rideId) },
                                        colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Start", fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { cancelTargetRideId = ride.rideId },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Cancel, contentDescription = null, tint = ErrorRed)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Cancel", color = ErrorRed, fontSize = 12.sp)
                                    }
                                } else if (ride.status == "IN_PROGRESS") {
                                    Button(
                                        onClick = { onCompleteRide(ride.rideId) },
                                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Complete", fontSize = 12.sp)
                                    }
                                }
                            }

                            if (bookings != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(color = BorderLight)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Passenger Bookings (${bookings.size})",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryNavy
                                    )
                                )
                                if (bookings.isEmpty()) {
                                    Text(
                                        text = "No passenger bookings on this ride yet.",
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                    )
                                } else {
                                    bookings.forEach { bk ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${bk.passengerName} (${bk.seatsBooked} seat, ${bk.rideOptionType})",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Text(
                                                text = "${bk.status} • ₹${bk.paidAmount.toInt()}/${bk.finalAmount.toInt()}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = RoyalBlue,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (showPublishDialog) {
        val defaultAirport = remember { com.ridemitra.app.domain.model.indianAirportsList.first() }
        val defaultDest = remember {
            com.ridemitra.app.domain.model.getDestinationsForAirport(defaultAirport.code).firstOrNull()
        }
        val defaultDeparture = remember { java.time.LocalDateTime.now().plusMinutes(90) }
        val dateFormatter = remember { java.time.format.DateTimeFormatter.ISO_LOCAL_DATE }
        val timeFormatter = remember { java.time.format.DateTimeFormatter.ofPattern("HH:mm") }

        var airportCode by remember { mutableStateOf(defaultAirport.code) }
        var airportName by remember { mutableStateOf(defaultAirport.name) }
        var terminal by remember { mutableStateOf(defaultAirport.defaultTerminal) }
        var pillar by remember {
            mutableStateOf(defaultAirport.pickupPillars.firstOrNull() ?: "Pillar 14B")
        }
        var destinationName by remember {
            mutableStateOf(defaultDest?.name ?: "DLF Cyber City, Phase 2")
        }
        var locality by remember {
            mutableStateOf(defaultDest?.locality ?: "Gurugram, Haryana")
        }
        var departureDateText by remember { mutableStateOf(defaultDeparture.toLocalDate().format(dateFormatter)) }
        var departureTimeText by remember { mutableStateOf(defaultDeparture.toLocalTime().format(timeFormatter)) }
        var seatsText by remember { mutableStateOf(maxAllowedSeats.coerceIn(1, 3).toString()) }
        var luggageText by remember { mutableStateOf("2") }
        var fareText by remember { mutableStateOf("500") }
        var notesText by remember { mutableStateOf("") }
        var publishValidationError by remember { mutableStateOf<String?>(null) }

        val matchedAirport = com.ridemitra.app.domain.model.indianAirportsList.firstOrNull {
            it.code.equals(airportCode.trim(), ignoreCase = true)
        }
        val airportSuggestions = com.ridemitra.app.domain.model.indianAirportsList.take(6)
        val destinationSuggestions = com.ridemitra.app.domain.model.getDestinationsForAirport(
            airportCode.trim().uppercase().ifBlank { "DEL" }
        )

        AlertDialog(
            onDismissRequest = { showPublishDialog = false },
            title = { Text("Publish Airport Ride", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Quick Select Airport",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = RoyalBlue
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        airportSuggestions.forEach { ap ->
                            val selected = airportCode.trim().equals(ap.code, ignoreCase = true)
                            androidx.compose.material3.FilterChip(
                                selected = selected,
                                onClick = {
                                    airportCode = ap.code
                                    airportName = ap.name
                                    terminal = ap.defaultTerminal
                                    pillar = ap.pickupPillars.firstOrNull() ?: ""
                                    val firstDest = com.ridemitra.app.domain.model
                                        .getDestinationsForAirport(ap.code)
                                        .firstOrNull()
                                    if (firstDest != null) {
                                        destinationName = firstDest.name
                                        locality = firstDest.locality
                                    }
                                    publishValidationError = null
                                },
                                label = { Text(ap.code) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = airportCode,
                            onValueChange = { code ->
                                airportCode = code
                                val matched = com.ridemitra.app.domain.model.indianAirportsList.firstOrNull {
                                    it.code.equals(code.trim(), ignoreCase = true)
                                }
                                if (matched != null) {
                                    airportName = matched.name
                                }
                                publishValidationError = null
                            },
                            label = { Text("Code (DEL)") },
                            modifier = Modifier.weight(0.35f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = airportName,
                            onValueChange = { airportName = it; publishValidationError = null },
                            label = { Text("Airport Name") },
                            modifier = Modifier.weight(0.65f),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = terminal,
                        onValueChange = { terminal = it; publishValidationError = null },
                        label = { Text("Pickup Terminal") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = pillar,
                        onValueChange = { pillar = it },
                        label = { Text("Pickup Pillar / Bay") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    if (matchedAirport != null && matchedAirport.pickupPillars.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            matchedAirport.pickupPillars.forEach { p ->
                                androidx.compose.material3.FilterChip(
                                    selected = pillar == p,
                                    onClick = { pillar = p },
                                    label = { Text(p, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    if (destinationSuggestions.isNotEmpty()) {
                        Text(
                            text = "Popular Drop Points",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = RoyalBlue
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            destinationSuggestions.forEach { dest ->
                                androidx.compose.material3.FilterChip(
                                    selected = destinationName == dest.name,
                                    onClick = {
                                        destinationName = dest.name
                                        locality = dest.locality
                                        publishValidationError = null
                                    },
                                    label = { Text(dest.name, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = destinationName,
                        onValueChange = { destinationName = it; publishValidationError = null },
                        label = { Text("Destination") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = locality,
                        onValueChange = { locality = it; publishValidationError = null },
                        label = { Text("Locality / City Area") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text(
                        text = "Departure Date & Time (min 20m from now)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = RoyalBlue
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(30L to "+30m", 90L to "+90m", 180L to "+3h", 1440L to "+24h").forEach { (mins, label) ->
                            androidx.compose.material3.FilterChip(
                                selected = false,
                                onClick = {
                                    val target = java.time.LocalDateTime.now().plusMinutes(mins)
                                    departureDateText = target.toLocalDate().format(dateFormatter)
                                    departureTimeText = target.toLocalTime().format(timeFormatter)
                                    publishValidationError = null
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = departureDateText,
                            onValueChange = { departureDateText = it; publishValidationError = null },
                            label = { Text("Date (yyyy-MM-dd)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = departureTimeText,
                            onValueChange = { departureTimeText = it; publishValidationError = null },
                            label = { Text("Time (HH:mm)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = seatsText,
                            onValueChange = { seatsText = it; publishValidationError = null },
                            label = { Text("Seats (1-$maxAllowedSeats)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = luggageText,
                            onValueChange = { luggageText = it; publishValidationError = null },
                            label = { Text("Luggage (0-6)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = fareText,
                        onValueChange = { fareText = it; publishValidationError = null },
                        label = { Text("Fare per Seat (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Ride Notes / Category Note (optional)") },
                        placeholder = { Text("Supports Shared Airport Pool & Dedicated Solo Ride") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text(
                        text = "Ride Category: Eligible for both Shared Airport Pool and Dedicated Solo Ride bookings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RoyalBlue
                    )
                    publishValidationError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorRed,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isPublishing,
                    onClick = {
                        val trimmedCode = airportCode.trim().uppercase()
                        val trimmedAirportName = airportName.trim().ifBlank { "$trimmedCode Airport" }
                        val trimmedTerminal = terminal.trim()
                        val trimmedDest = destinationName.trim()
                        val trimmedLocality = locality.trim()
                        val seatsVal = seatsText.trim().toIntOrNull()
                        val luggageVal = luggageText.trim().toIntOrNull()
                        val fareVal = fareText.trim().toDoubleOrNull()

                        val parsedDateTime = try {
                            val d = java.time.LocalDate.parse(departureDateText.trim(), dateFormatter)
                            val t = java.time.LocalTime.parse(departureTimeText.trim(), timeFormatter)
                            java.time.LocalDateTime.of(d, t)
                        } catch (_: Exception) {
                            null
                        }
                        val minsFromNow = parsedDateTime?.let {
                            java.time.Duration.between(java.time.LocalDateTime.now(), it).toMinutes()
                        }

                        when {
                            !trimmedCode.matches(Regex("^[A-Z0-9]{3,10}$")) ->
                                publishValidationError = "Airport code must be 3-10 alphanumeric characters (e.g. DEL)."
                            trimmedTerminal.length < 2 ->
                                publishValidationError = "Pickup terminal must be at least 2 characters."
                            trimmedDest.length < 2 ->
                                publishValidationError = "Destination must be at least 2 characters."
                            trimmedLocality.length < 2 ->
                                publishValidationError = "Locality must be at least 2 characters."
                            minsFromNow == null ->
                                publishValidationError = "Enter Departure Date as yyyy-MM-dd and Time as HH:mm."
                            minsFromNow < 20L ->
                                publishValidationError = "Departure date & time must be at least 20 minutes from now."
                            seatsVal == null || seatsVal !in 1..maxAllowedSeats.coerceAtLeast(1) ->
                                publishValidationError = "Available seats must be between 1 and $maxAllowedSeats."
                            luggageVal == null || luggageVal !in 0..6 ->
                                publishValidationError = "Luggage capacity must be between 0 and 6 bags."
                            fareVal == null || fareVal < 1.0 ->
                                publishValidationError = "Fare per seat must be at least ₹1."
                            else -> {
                                onPublishRide(
                                    trimmedCode,
                                    trimmedAirportName,
                                    trimmedTerminal,
                                    pillar.trim().takeIf { it.isNotBlank() },
                                    trimmedDest,
                                    trimmedLocality,
                                    minsFromNow,
                                    seatsVal,
                                    luggageVal,
                                    fareVal,
                                    notesText.trim().takeIf { it.isNotBlank() }
                                )
                                showPublishDialog = false
                            }
                        }
                    }
                ) {
                    Text("Publish")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPublishDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (cancelTargetRideId != null) {
        AlertDialog(
            onDismissRequest = { cancelTargetRideId = null },
            title = { Text("Cancel Ride #${cancelTargetRideId}") },
            text = {
                OutlinedTextField(
                    value = cancelReason,
                    onValueChange = { cancelReason = it },
                    label = { Text("Reason (min 10 characters)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed),
                    onClick = {
                        val id = cancelTargetRideId ?: return@Button
                        onCancelRide(id, cancelReason)
                        cancelReason = ""
                        cancelTargetRideId = null
                    }
                ) {
                    Text("Confirm Cancel")
                }
            },
            dismissButton = {
                TextButton(onClick = { cancelTargetRideId = null }) { Text("Keep Ride") }
            }
        )
    }
}
