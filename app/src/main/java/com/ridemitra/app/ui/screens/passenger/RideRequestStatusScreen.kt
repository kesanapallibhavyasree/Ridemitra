package com.ridemitra.app.ui.screens.passenger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.ridemitra.app.data.remote.dto.RefundResponse
import com.ridemitra.app.data.remote.dto.RideRequestResponse
import com.ridemitra.app.domain.model.FareEstimate
import com.ridemitra.app.ui.components.BadgeVariant
import com.ridemitra.app.ui.components.RideMitraButton
import com.ridemitra.app.ui.components.RideMitraCard
import com.ridemitra.app.ui.components.RideMitraHeader
import com.ridemitra.app.ui.components.RideMitraOutlinedButton
import com.ridemitra.app.ui.components.StatusBadge
import com.ridemitra.app.ui.theme.BackgroundLight
import com.ridemitra.app.ui.theme.BorderLight
import com.ridemitra.app.ui.theme.ErrorRed
import com.ridemitra.app.ui.theme.PrimaryGradient
import com.ridemitra.app.ui.theme.PrimaryNavy
import com.ridemitra.app.ui.theme.RoyalBlue
import com.ridemitra.app.ui.theme.SuccessGreen
import com.ridemitra.app.ui.theme.TealAccent
import com.ridemitra.app.ui.theme.TextMuted
import com.ridemitra.app.ui.theme.TextSecondary
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val REQ_IST_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a 'IST'").withZone(ZoneId.of("Asia/Kolkata"))

private fun formatRequestIst(isoTimestamp: String?): String {
    if (isoTimestamp.isNullOrBlank()) return "N/A"
    return try {
        REQ_IST_FORMATTER.format(Instant.parse(isoTimestamp))
    } catch (_: Exception) {
        isoTimestamp
    }
}

/**
 * Displays the passenger's Path 2 ride request lifecycle:
 * - Strictly withholds any driver/vehicle confirmation while DRIVER_ALLOCATION_PENDING.
 * - Shows assigned driver/vehicle details and converted booking ref once a driver accepts (ASSIGNED).
 * - Discloses automatic 100% refund upon allocation deadline timeout or >60m 5% cancellation rule.
 */
@Composable
fun RideRequestStatusScreen(
    rideRequest: RideRequestResponse,
    refund: RefundResponse? = null,
    isLoading: Boolean = false,
    onRefreshStatus: () -> Unit,
    onPayAdvance: () -> Unit,
    onCancelRequest: (String) -> Unit,
    onViewMyRides: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    var showCancelConfirm by remember { mutableStateOf(false) }

    val isAssigned = rideRequest.status == "ASSIGNED" && !rideRequest.assignedDriverName.isNullOrBlank()
    val isPendingAllocation = rideRequest.status == "DRIVER_ALLOCATION_PENDING"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        RideMitraHeader(
            title = if (isAssigned) "Driver Allocated!" else "Driver Allocation Status",
            subtitle = "Request ${rideRequest.requestReference}",
            onBackClick = onBackHome
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isAssigned) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFF0FDF4))
                        .border(1.dp, Color(0xFFBBF7D0), RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = SuccessGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Driver Assigned & Booking Confirmed",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF166534)
                                )
                            )
                        }
                        Text(
                            text = "Driver: ${rideRequest.assignedDriverName} (${rideRequest.assignedDriverRating ?: 4.8}★)",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                        )
                        Text(
                            text = "Vehicle: ${rideRequest.assignedVehicleModel ?: "Commercial Cab"} • ${rideRequest.assignedVehicleRegistration ?: ""}",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                        )
                        rideRequest.assignedDriverPhone?.let { phone ->
                            Text(
                                text = "Driver Contact: $phone",
                                style = MaterialTheme.typography.bodySmall.copy(color = SuccessGreen, fontWeight = FontWeight.SemiBold)
                            )
                        }
                        rideRequest.convertedBookingReference?.let { bkRef ->
                            Text(
                                text = "Confirmed Booking Ref: $bkRef",
                                style = MaterialTheme.typography.labelSmall.copy(color = RoyalBlue, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isPendingAllocation) Color(0xFFEFF6FF) else Color(0xFFFEF2F2))
                        .border(
                            1.dp,
                            if (isPendingAllocation) Color(0xFFBFDBFE) else Color(0xFFFCA5A5),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBadge(
                                text = rideRequest.status,
                                variant = if (isPendingAllocation) BadgeVariant.WARNING else BadgeVariant.NEUTRAL
                            )
                            Icon(
                                imageVector = if (isPendingAllocation) Icons.Default.Schedule else Icons.Default.DirectionsCar,
                                contentDescription = null,
                                tint = if (isPendingAllocation) RoyalBlue else ErrorRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = when {
                                isPendingAllocation && rideRequest.advancePaid ->
                                    "10% advance received. Waiting for an eligible verified driver to accept your request. No driver is confirmed yet."
                                isPendingAllocation ->
                                    "Request created. Complete the 10% advance payment so eligible drivers can accept your ride."
                                rideRequest.status == "EXPIRED_NO_DRIVER" ->
                                    "Allocation deadline elapsed with no driver acceptance. Your 10% advance is eligible for 100% automatic refund."
                                else ->
                                    rideRequest.cancellationReason ?: "Request status: ${rideRequest.status}"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(color = PrimaryNavy, lineHeight = 18.sp)
                        )
                        if (isPendingAllocation && rideRequest.advancePaid && !rideRequest.allocationExpiresAt.isNullOrBlank()) {
                            Text(
                                text = "Driver allocation deadline: ${formatRequestIst(rideRequest.allocationExpiresAt)}",
                                style = MaterialTheme.typography.labelSmall.copy(color = RoyalBlue, fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
            }

            RideMitraCard(modifier = Modifier.fillMaxWidth(), elevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${rideRequest.sourceAirportCode} (${rideRequest.pickupTerminal}${rideRequest.pickupPillar?.let { " • $it" } ?: ""}) → ${rideRequest.destinationName}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                    )
                    Text(
                        text = "${rideRequest.destinationLocality} • Departure: ${formatRequestIst(rideRequest.departureTime)}",
                        style = MaterialTheme.typography.bodySmall.copy(color = RoyalBlue, fontWeight = FontWeight.Medium)
                    )
                    Text(
                        text = "${rideRequest.rideOptionType} • ${rideRequest.requestedSeats} passenger(s) • ${rideRequest.requiredLuggageBags} bag(s)",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                    )
                    HorizontalDivider(color = BorderLight)
                    if (rideRequest.discountAmount > 0.0) {
                        Text(
                            text = "Original Estimated Fare: ${FareEstimate.formatCurrency(rideRequest.originalAmount)} • ${rideRequest.discountCode ?: "SOLO10"} (-10%): -${FareEstimate.formatCurrency(rideRequest.discountAmount)}",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                        )
                    }
                    val remaining = (rideRequest.finalAmount - rideRequest.paidAmount).coerceAtLeast(0.0)
                    Text(
                        text = "Total Estimated Fare: ${FareEstimate.formatCurrency(rideRequest.finalAmount)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                    )
                    Text(
                        text = "Paid Advance: ${FareEstimate.formatCurrency(rideRequest.paidAmount)} • Remaining Balance: ${FareEstimate.formatCurrency(remaining)}",
                        style = MaterialTheme.typography.bodySmall.copy(color = SuccessGreen, fontWeight = FontWeight.SemiBold)
                    )
                    if (refund != null) {
                        HorizontalDivider(color = BorderLight)
                        Text(
                            text = "Refund ${refund.refundReference}: ${FareEstimate.formatCurrency(refund.refundAmount)} (${refund.refundPercentage.toInt()}% • ${refund.status})",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (refund.status == "FAILED") ErrorRed else SuccessGreen,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Text(
                        text = "Refund Policy: Auto 100% advance refund if no driver accepts before deadline; passenger cancellation >60m before departure refunds 5% of total fare.",
                        style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                    )
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryNavy)
                }
            }

            if (isPendingAllocation && !rideRequest.advancePaid) {
                RideMitraButton(
                    text = "Pay 10% Advance (${FareEstimate.formatCurrency(rideRequest.advanceAmount)})",
                    onClick = onPayAdvance,
                    gradient = PrimaryGradient
                )
            }

            if (isPendingAllocation && rideRequest.advancePaid) {
                RideMitraButton(
                    text = "Check Driver Allocation Status",
                    onClick = onRefreshStatus,
                    gradient = PrimaryGradient,
                    trailingIcon = Icons.Default.Refresh
                )
            }

            if (isPendingAllocation) {
                RideMitraOutlinedButton(
                    text = "Cancel Ride Request",
                    onClick = { showCancelConfirm = true },
                    borderColor = Color(0xFFFCA5A5),
                    textColor = ErrorRed
                )
            }

            RideMitraOutlinedButton(
                text = "View My Rides",
                onClick = onViewMyRides,
                borderColor = RoyalBlue,
                textColor = RoyalBlue
            )
            RideMitraOutlinedButton(
                text = "Back to Home",
                onClick = onBackHome,
                borderColor = TealAccent,
                textColor = TealAccent
            )
        }
    }

    if (showCancelConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelConfirm = false },
            title = { Text("Cancel ${rideRequest.requestReference}?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (rideRequest.advancePaid) {
                        "Cancelling before driver acceptance >60 minutes before departure refunds 5% of total fare (within 60 minutes: non-refundable)."
                    } else {
                        "No advance has been paid yet. Your request will be cancelled immediately."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelConfirm = false
                        onCancelRequest("Passenger cancelled ride request prior to allocation.")
                    }
                ) {
                    Text("Confirm Cancel", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirm = false }) {
                    Text("Keep Waiting")
                }
            }
        )
    }
}
