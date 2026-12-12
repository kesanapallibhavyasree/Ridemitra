package com.ridemitra.app.ui.screens.passenger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridemitra.app.data.remote.dto.BookingResponse
import com.ridemitra.app.data.remote.dto.RefundResponse
import com.ridemitra.app.data.remote.dto.RideRequestResponse
import com.ridemitra.app.domain.model.BookingStatus
import com.ridemitra.app.domain.model.FareEstimate
import com.ridemitra.app.domain.model.RideBooking
import com.ridemitra.app.domain.model.RideOptionType
import com.ridemitra.app.domain.model.sampleActiveBookings
import com.ridemitra.app.ui.components.AirportIconBadge
import com.ridemitra.app.ui.components.BadgeVariant
import com.ridemitra.app.ui.components.RideMitraButton
import com.ridemitra.app.ui.components.RideMitraCard
import com.ridemitra.app.ui.components.RideMitraHeader
import com.ridemitra.app.ui.components.RideMitraOutlinedButton
import com.ridemitra.app.ui.components.StatusBadge
import com.ridemitra.app.ui.theme.BackgroundLight
import com.ridemitra.app.ui.theme.BorderLight
import com.ridemitra.app.ui.theme.CardBackground
import com.ridemitra.app.ui.theme.ErrorRed
import com.ridemitra.app.ui.theme.PrimaryGradient
import com.ridemitra.app.ui.theme.PrimaryNavy
import com.ridemitra.app.ui.theme.RoyalBlue
import com.ridemitra.app.ui.theme.SuccessGreen
import com.ridemitra.app.ui.theme.SurfaceVariantLight
import com.ridemitra.app.ui.theme.TealAccent
import com.ridemitra.app.ui.theme.TextMuted
import com.ridemitra.app.ui.theme.TextPrimary
import com.ridemitra.app.ui.theme.TextSecondary
import com.ridemitra.app.ui.theme.WarningAmber

/**
 * Screen 16: My Rides Screen.
 * Shows active and upcoming airport rides, start OTP, driver details, and
 * cancellation action evaluating exact business refund rules:
 * - > 1 hour before scheduled departure: refund 5% of total ride fare.
 * - <= 1 hour or post-departure: no refund.
 */
@Composable
fun MyRidesScreen(
    activeBookings: List<RideBooking> = sampleActiveBookings,
    onViewRideHistory: () -> Unit,
    onBookNewRide: () -> Unit,
    onRideCancelled: (String) -> Unit = {},
    allBackendBookings: List<BookingResponse>? = null,
    refundsByBookingId: Map<Long, RefundResponse> = emptyMap(),
    rideRequests: List<RideRequestResponse> = emptyList(),
    refundsByRideRequestId: Map<Long, RefundResponse> = emptyMap(),
    isLoading: Boolean = false,
    onRefresh: () -> Unit = {},
    onPayPendingBooking: (BookingResponse) -> Unit = {},
    onLoadRefund: (Long) -> Unit = {},
    onPayPendingRequest: (RideRequestResponse) -> Unit = {},
    onViewRequestDetails: (RideRequestResponse) -> Unit = {},
    onCancelRideRequest: (Long, String) -> Unit = { _, _ -> },
    onLoadRequestRefund: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var bookingToCancel by remember { mutableStateOf<RideBooking?>(null) }
    var backendBookingToCancel by remember { mutableStateOf<BookingResponse?>(null) }
    var selectedFilter by remember { mutableStateOf("ALL") }
    var cancellationNotice by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        RideMitraHeader(
            title = "My Airport Rides",
            subtitle = "Upcoming, Pending, Completed & Cancelled Bookings",
            actions = {
                if (allBackendBookings != null) {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PrimaryNavy)
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onViewRideHistory() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "History",
                            tint = RoyalBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Past Rides",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = RoyalBlue,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        )

        if (allBackendBookings != null) {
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
                        selected = selectedFilter == key,
                        onClick = { selectedFilter = key },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }

            val filtered = remember(allBackendBookings, selectedFilter) {
                if (selectedFilter == "ALL") allBackendBookings
                else if (selectedFilter == "CANCELLED") allBackendBookings.filter { it.status == "CANCELLED" || it.status == "EXPIRED" }
                else allBackendBookings.filter { it.status == selectedFilter }
            }

            val filteredRequests = remember(rideRequests, allBackendBookings, selectedFilter) {
                val visibleReqs = rideRequests.filterNot { rr ->
                    rr.status == "ASSIGNED" && allBackendBookings.any { bk -> bk.bookingId == rr.convertedBookingId }
                }
                when (selectedFilter) {
                    "ALL" -> visibleReqs
                    "PENDING_PAYMENT" -> visibleReqs.filter { it.status == "DRIVER_ALLOCATION_PENDING" }
                    "CONFIRMED" -> visibleReqs.filter { it.status == "ASSIGNED" }
                    "CANCELLED" -> visibleReqs.filter { it.status == "CANCELLED" || it.status == "EXPIRED_NO_DRIVER" || it.status == "EXPIRED_UNPAID" }
                    else -> emptyList()
                }
            }

            if (isLoading && filtered.isEmpty() && filteredRequests.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryNavy)
                }
            } else if (filtered.isEmpty() && filteredRequests.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No Bookings Found",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Book a Shared Airport Pool or Dedicated Solo Ride to see it here.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        RideMitraButton(
                            text = "Book Airport Ride",
                            onClick = onBookNewRide,
                            gradient = PrimaryGradient
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (filteredRequests.isNotEmpty()) {
                        item {
                            Text(
                                text = "On-Demand Airport Ride Requests (${filteredRequests.size})",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = RoyalBlue,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(filteredRequests, key = { "req-${it.rideRequestId}" }) { rr ->
                            val reqRefund = refundsByRideRequestId[rr.rideRequestId]
                            RideMitraCard(modifier = Modifier.fillMaxWidth(), borderColor = RoyalBlue.copy(alpha = 0.35f), elevation = 2.dp) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Request ${rr.requestReference}",
                                                style = MaterialTheme.typography.labelSmall.copy(color = RoyalBlue, fontWeight = FontWeight.Bold)
                                            )
                                            Text(
                                                text = "${rr.sourceAirportCode} (${rr.pickupTerminal}) → ${rr.destinationName}",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                            )
                                            Text(
                                                text = when {
                                                    rr.status == "ASSIGNED" && !rr.assignedDriverName.isNullOrBlank() ->
                                                        "Driver: ${rr.assignedDriverName} • ${rr.assignedVehicleModel ?: "Cab"} (${rr.assignedVehicleRegistration ?: ""})"
                                                    rr.status == "DRIVER_ALLOCATION_PENDING" && rr.advancePaid ->
                                                        "Awaiting eligible driver acceptance (no driver assigned yet)"
                                                    rr.status == "DRIVER_ALLOCATION_PENDING" ->
                                                        "Advance payment pending before driver dispatch"
                                                    else -> rr.cancellationReason ?: rr.status
                                                },
                                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                            )
                                        }
                                        StatusBadge(
                                            text = rr.status,
                                            variant = when (rr.status) {
                                                "ASSIGNED" -> BadgeVariant.SUCCESS
                                                "DRIVER_ALLOCATION_PENDING" -> BadgeVariant.WARNING
                                                else -> BadgeVariant.NEUTRAL
                                            }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    val reqRemaining = (rr.finalAmount - rr.paidAmount).coerceAtLeast(0.0)
                                    Text(
                                        text = "${rr.rideOptionType} • ${rr.requestedSeats} seat(s) • Total: ${FareEstimate.formatCurrency(rr.finalAmount)} • Paid: ${FareEstimate.formatCurrency(rr.paidAmount)} • Remaining: ${FareEstimate.formatCurrency(reqRemaining)}",
                                        style = MaterialTheme.typography.bodySmall.copy(color = PrimaryNavy, fontWeight = FontWeight.SemiBold)
                                    )
                                    if (rr.status == "DRIVER_ALLOCATION_PENDING" && !rr.advancePaid) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        RideMitraButton(
                                            text = "Pay 10% Advance (${FareEstimate.formatCurrency(rr.advanceAmount)})",
                                            onClick = { onPayPendingRequest(rr) },
                                            gradient = PrimaryGradient
                                        )
                                    } else if (rr.status == "DRIVER_ALLOCATION_PENDING") {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            RideMitraOutlinedButton(
                                                text = "Track Allocation",
                                                onClick = { onViewRequestDetails(rr) },
                                                borderColor = RoyalBlue,
                                                textColor = RoyalBlue,
                                                modifier = Modifier.weight(1f),
                                                height = 36.dp
                                            )
                                            RideMitraOutlinedButton(
                                                text = "Cancel",
                                                onClick = { onCancelRideRequest(rr.rideRequestId, "Passenger cancelled pending airport ride request.") },
                                                borderColor = Color(0xFFFCA5A5),
                                                textColor = ErrorRed,
                                                modifier = Modifier.weight(1f),
                                                height = 36.dp
                                            )
                                        }
                                    } else if (rr.status == "CANCELLED" || rr.status == "EXPIRED_NO_DRIVER") {
                                        if (reqRefund != null) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Refund ${reqRefund.refundReference}: ${FareEstimate.formatCurrency(reqRefund.refundAmount)} (${reqRefund.refundPercentage.toInt()}% • ${reqRefund.status})",
                                                style = MaterialTheme.typography.bodySmall.copy(color = SuccessGreen, fontWeight = FontWeight.SemiBold)
                                            )
                                        } else if (rr.paidAmount > 0.0) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            RideMitraOutlinedButton(
                                                text = "View Request Refund",
                                                onClick = { onLoadRequestRefund(rr.rideRequestId) },
                                                borderColor = RoyalBlue,
                                                textColor = RoyalBlue,
                                                height = 36.dp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(filtered, key = { it.bookingId }) { bk ->
                        val refund = refundsByBookingId[bk.bookingId]
                        RideMitraCard(modifier = Modifier.fillMaxWidth(), elevation = 2.dp) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Ref: ${bk.bookingReference}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = RoyalBlue, fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = "${bk.sourceAirportCode} (${bk.pickupTerminal}) → ${bk.destinationName}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                        )
                                        Text(
                                            text = "${bk.driverName} • ${bk.vehicleCategory} (${bk.vehicleRegistrationNumber})",
                                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                        )
                                    }
                                    StatusBadge(
                                        text = bk.status,
                                        variant = when (bk.status) {
                                            "CONFIRMED", "COMPLETED" -> BadgeVariant.SUCCESS
                                            "PENDING_PAYMENT" -> BadgeVariant.WARNING
                                            else -> BadgeVariant.NEUTRAL
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider(color = BorderLight)
                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "${bk.rideOptionType} • ${bk.seatsBooked} seat(s) • ${bk.luggageBagsBooked} bag(s)",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                )
                                val remainingBalance = (bk.finalAmount - bk.paidAmount).coerceAtLeast(0.0)
                                Text(
                                    text = "Total: ${FareEstimate.formatCurrency(bk.finalAmount)} • Paid: ${FareEstimate.formatCurrency(bk.paidAmount)} • Remaining: ${FareEstimate.formatCurrency(remainingBalance)}",
                                    style = MaterialTheme.typography.bodySmall.copy(color = PrimaryNavy, fontWeight = FontWeight.SemiBold)
                                )

                                if (bk.status == "PENDING_PAYMENT") {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Pay 10% advance (${FareEstimate.formatCurrency(bk.advanceAmount)}) before ${bk.paymentExpiresAt.take(19)}",
                                        style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB45309))
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    RideMitraButton(
                                        text = "Pay 10% Advance (${FareEstimate.formatCurrency(bk.advanceAmount)})",
                                        onClick = { onPayPendingBooking(bk) },
                                        gradient = PrimaryGradient
                                    )
                                }

                                if (bk.status == "CANCELLED") {
                                    bk.cancellationReason?.let { reason ->
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Reason: $reason",
                                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                                        )
                                    }
                                    if (refund != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Refund ${refund.refundReference}: ${FareEstimate.formatCurrency(refund.refundAmount)} (${refund.status})",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = if (refund.status == "FAILED") ErrorRed else SuccessGreen,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                    } else if (bk.paidAmount <= 0.0) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "No advance captured (₹0 paid) • Refund: ₹0 (NOT_APPLICABLE)",
                                            style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        RideMitraOutlinedButton(
                                            text = "View Refund Details",
                                            onClick = { onLoadRefund(bk.bookingId) },
                                            borderColor = RoyalBlue,
                                            textColor = RoyalBlue,
                                            height = 36.dp
                                        )
                                    }
                                }

                                if (bk.status == "PENDING_PAYMENT" || bk.status == "CONFIRMED") {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    RideMitraOutlinedButton(
                                        text = "Cancel Booking",
                                        onClick = { backendBookingToCancel = bk },
                                        borderColor = Color(0xFFFCA5A5),
                                        textColor = ErrorRed,
                                        height = 36.dp
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }

            if (backendBookingToCancel != null) {
                val bk = backendBookingToCancel!!
                val minsToDeparture = try {
                    java.time.Duration.between(java.time.Instant.now(), java.time.Instant.parse(bk.departureTime)).toMinutes()
                } catch (_: Exception) {
                    0L
                }
                val eligiblePreviewRefund = if (bk.paidAmount > 0.0 && minsToDeparture > 60L) {
                    val fivePct = kotlin.math.round(bk.finalAmount * 5.0) / 100.0
                    minOf(fivePct, bk.paidAmount)
                } else {
                    0.0
                }
                AlertDialog(
                    onDismissRequest = { backendBookingToCancel = null },
                    title = { Text("Cancel ${bk.bookingReference}?", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Estimated refund: ${FareEstimate.formatCurrency(eligiblePreviewRefund)} (Paid: ${FareEstimate.formatCurrency(bk.paidAmount)}).",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = if (eligiblePreviewRefund > 0.0) Color(0xFF15803D) else Color(0xFFB45309),
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "Policy: Cancellations > 60 minutes before departure receive 5% of total booking amount (capped at paid amount). Cancellations ≤ 60 minutes or unpaid receive ₹0.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                onRideCancelled(bk.bookingId.toString())
                                backendBookingToCancel = null
                            }
                        ) {
                            Text("Confirm Cancellation", color = ErrorRed, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { backendBookingToCancel = null }) {
                            Text("Keep Ride", color = RoyalBlue)
                        }
                    }
                )
            }
            return
        }

        if (activeBookings.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AirportIconBadge(
                        icon = Icons.Default.DirectionsCar,
                        size = 64.dp,
                        iconSize = 32.dp,
                        tint = TextSecondary,
                        background = SurfaceVariantLight
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "No Active Airport Bookings",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = PrimaryNavy
                        )
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Heading to or from the airport? Book a shared pool or solo ride with live flight tracking.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TextSecondary
                        ),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    RideMitraButton(
                        text = "Book Airport Ride",
                        onClick = onBookNewRide,
                        gradient = PrimaryGradient
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(activeBookings, key = { it.bookingId }) { booking ->
                    val fare = booking.fareEstimate

                    RideMitraCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = RoyalBlue.copy(alpha = 0.4f),
                        elevation = 3.dp
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Top Row: Status & Booking ID
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    StatusBadge(
                                        text = booking.status.label.uppercase(),
                                        variant = when (booking.status) {
                                            BookingStatus.CONFIRMED -> BadgeVariant.SUCCESS
                                            BookingStatus.IN_PROGRESS -> BadgeVariant.TEAL
                                            else -> BadgeVariant.ROYAL
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "#${booking.bookingId}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = TextMuted,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }

                                Text(
                                    text = if (booking.rideType == RideOptionType.SHARED_POOL) "Shared Pool" else "Solo Cab",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = RoyalBlue
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Start OTP Banner
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PrimaryNavy)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "TRIP START OTP:",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = TealAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = booking.startOtp,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = CardBackground,
                                        letterSpacing = 4.sp
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Pickup & Drop Route
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(TealAccent)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Pickup: ${booking.pickupPillar} (${booking.terminal})",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryNavy
                                        )
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFEF4444))
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Drop: ${booking.destination.name} (${booking.destination.locality})",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary
                                        )
                                    )
                                }
                            }

                            if (booking.driverVehicleInfo != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(color = BorderLight)
                                Spacer(modifier = Modifier.height(10.dp))

                                val driver = booking.driverVehicleInfo
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "${driver.vehicleModel} • ${driver.vehicleNumber}",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary
                                            )
                                        )
                                        Text(
                                            text = "Driver: ${driver.driverName} (${driver.rating}★)",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        )
                                    }

                                    StatusBadge(
                                        text = "N-1 COMPLIANT",
                                        variant = BadgeVariant.TEAL
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = BorderLight)
                            Spacer(modifier = Modifier.height(12.dp))

                            // Payment summary & Cancel CTA
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "10% Advance Paid: ₹${fare.roundedAdvanceDeposit}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = SuccessGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    Text(
                                        text = "Balance due at drop: ₹${fare.roundedRemainingBalance}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = TextSecondary
                                        )
                                    )
                                }

                                RideMitraOutlinedButton(
                                    text = "Cancel",
                                    onClick = { bookingToCancel = booking },
                                    borderColor = Color(0xFFFCA5A5),
                                    textColor = ErrorRed,
                                    height = 36.dp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Cancellation Confirmation Dialog (Evaluating strict business refund tier)
        if (bookingToCancel != null) {
            val booking = bookingToCancel!!
            val eligibleRefund = booking.calculateCancellationRefund()

            AlertDialog(
                onDismissRequest = { bookingToCancel = null },
                title = {
                    Text(
                        text = "Cancel Booking #${booking.bookingId}?",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "Cancellation Policy Evaluation:",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = PrimaryNavy
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (eligibleRefund > 0.0) {
                            Text(
                                text = "• Scheduled pickup is more than 1 hour away.\n• You are eligible for a 5% refund of total ride fare (₹${eligibleRefund.toInt()}).",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color(0xFF15803D),
                                    lineHeight = 17.sp
                                )
                            )
                        } else {
                            Text(
                                text = "• Scheduled pickup is within 1 hour or post-departure.\n• As per airport regulations, this cancellation is non-refundable (0% refund).",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color(0xFFB45309),
                                    lineHeight = 17.sp
                                )
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Note: Refund requests are submitted directly to the airport compliance desk. No fake automated refunds are issued.",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = TextMuted,
                                fontSize = 10.sp
                            )
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onRideCancelled(booking.bookingId)
                            bookingToCancel = null
                        }
                    ) {
                        Text("Confirm Cancellation", color = ErrorRed, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { bookingToCancel = null }) {
                        Text("Keep Ride", color = RoyalBlue)
                    }
                }
            )
        }
    }
}
