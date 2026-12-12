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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.ridemitra.app.data.remote.dto.PaymentResponse
import com.ridemitra.app.domain.model.FareEstimate
import com.ridemitra.app.ui.components.AirportIconBadge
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
import com.ridemitra.app.ui.theme.TextMuted
import com.ridemitra.app.ui.theme.TextPrimary
import com.ridemitra.app.ui.theme.TextSecondary
import com.ridemitra.app.ui.theme.WarningAmber
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant

/**
 * Dedicated Advance Payment Screen (SANDBOX / TEST PAYMENT).
 *
 * Booking creation strictly pauses in PENDING_PAYMENT while seats & luggage are held.
 * Payment verification and booking confirmation occur ONLY after the passenger explicitly
 * taps "Pay Test Advance". No fake UPI QR codes, card numbers, CVVs, or PINs are shown or stored.
 */
@Composable
fun AdvancePaymentScreen(
    booking: BookingResponse,
    payment: PaymentResponse?,
    isInitiating: Boolean,
    isVerifying: Boolean,
    failureMessage: String?,
    onPayTestAdvance: () -> Unit,
    onSimulateFailure: () -> Unit,
    onRetryInitiate: () -> Unit,
    onCancelBooking: () -> Unit,
    onPayLater: () -> Unit,
    onSearchRides: () -> Unit,
    onBackClick: () -> Unit,
    isDriverAllocationRequest: Boolean = false,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    var showCancelConfirmDialog by remember { mutableStateOf(false) }

    var remainingSeconds by remember(booking.bookingId, booking.paymentExpiresAt) {
        mutableStateOf(computeRemainingSeconds(booking.paymentExpiresAt))
    }
    LaunchedEffect(booking.bookingId, booking.paymentExpiresAt, booking.status) {
        while (booking.status == "PENDING_PAYMENT") {
            remainingSeconds = computeRemainingSeconds(booking.paymentExpiresAt)
            if ((remainingSeconds ?: 1L) <= 0L) break
            delay(1000L)
        }
    }

    val isExpired = booking.status == "EXPIRED" ||
        (booking.status == "PENDING_PAYMENT" && remainingSeconds != null && remainingSeconds!! <= 0L)
    val isCancelled = booking.status == "CANCELLED"
    val isFailed = payment?.status == "FAILED"
    val canPayAdvance = (booking.status == "PENDING_PAYMENT" || booking.status == "DRIVER_ALLOCATION_PENDING") &&
        !isExpired && !isInitiating && (!isFailed || isDriverAllocationRequest)

    val effectivePaymentStatus = when {
        isExpired -> "EXPIRED"
        isCancelled && payment?.status == "FAILED" -> "FAILED"
        isCancelled -> "CANCELLED"
        isInitiating -> "CREATING_ORDER"
        payment != null -> payment.status
        else -> "PENDING_PAYMENT"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        RideMitraHeader(
            title = "Advance Payment",
            subtitle = "Ref ${booking.bookingReference} • SANDBOX / TEST PAYMENT",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Honest Sandbox Disclosure Banner (No fake QR code)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFEF3C7))
                    .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(
                            text = "SANDBOX / TEST PAYMENT",
                            variant = BadgeVariant.WARNING,
                            icon = Icons.Default.Lock
                        )
                        StatusBadge(
                            text = booking.status,
                            variant = when (booking.status) {
                                "CONFIRMED" -> BadgeVariant.SUCCESS
                                "PENDING_PAYMENT" -> if (isExpired) BadgeVariant.NEUTRAL else BadgeVariant.ROYAL
                                else -> BadgeVariant.NEUTRAL
                            }
                        )
                    }
                    Text(
                        text = if (isDriverAllocationRequest) {
                            "SANDBOX / TEST PAYMENT • No real money is transferred. Paying the 10% advance keeps your request in DRIVER_ALLOCATION_PENDING until an eligible driver accepts (no driver is confirmed yet). Full 100% advance refund if no driver accepts before deadline."
                        } else {
                            "No real UPI QR or card gateway is connected in this build. No real money is transferred, and no card numbers, CVV, or UPI PINs are stored. Booking confirmation occurs only after you tap Pay Test Advance."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color(0xFF92400E),
                            lineHeight = 16.sp,
                            fontSize = 11.sp
                        )
                    )
                }
            }

            // Booking & Fare Breakdown Card
            RideMitraCard(modifier = Modifier.fillMaxWidth(), elevation = 3.dp) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            AirportIconBadge(
                                icon = Icons.Default.Payment,
                                size = 38.dp,
                                iconSize = 20.dp,
                                tint = RoyalBlue,
                                background = Color(0xFFDBEAFE)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (isDriverAllocationRequest) "Request ${booking.bookingReference}" else "Booking ${booking.bookingReference}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryNavy
                                    )
                                )
                                Text(
                                    text = "${booking.sourceAirportCode} (${booking.pickupTerminal}) → ${booking.destinationName}",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                )
                            }
                        }
                    }

                    Text(
                        text = if (isDriverAllocationRequest) {
                            "${booking.rideOptionType} • ${booking.seatsBooked} passenger(s) • ${booking.luggageBagsBooked} bag(s) • Driver allocated after payment"
                        } else {
                            "${booking.rideOptionType} • ${booking.seatsBooked} seat(s) & ${booking.luggageBagsBooked} bag(s) reserved"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = RoyalBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    )

                    HorizontalDivider(color = BorderLight)

                    if (booking.discountAmount > 0.0) {
                        PaymentSummaryRow("Original Fare", FareEstimate.formatCurrency(booking.originalAmount))
                        PaymentSummaryRow(
                            "Discount (${booking.discountCode ?: "SOLO10"})",
                            "- ${FareEstimate.formatCurrency(booking.discountAmount)}",
                            highlightColor = Color(0xFF0F8C7B)
                        )
                    }
                    PaymentSummaryRow(
                        "Total Ride Fare",
                        FareEstimate.formatCurrency(booking.finalAmount),
                        bold = true
                    )
                    PaymentSummaryRow(
                        "10% Advance Due Now",
                        FareEstimate.formatCurrency(booking.advanceAmount),
                        bold = true,
                        highlightColor = Color(0xFF166534)
                    )
                    PaymentSummaryRow(
                        "Remaining 90% Balance (Pay to Driver)",
                        FareEstimate.formatCurrency(booking.remainingAmount),
                        bold = true
                    )
                }
            }

            // Payment Order & Status Card
            RideMitraCard(modifier = Modifier.fillMaxWidth(), elevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sandbox Payment Status",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = PrimaryNavy
                            )
                        )
                        StatusBadge(
                            text = effectivePaymentStatus,
                            variant = when (effectivePaymentStatus) {
                                "CAPTURED" -> BadgeVariant.SUCCESS
                                "INITIATED", "CREATING_ORDER" -> BadgeVariant.WARNING
                                else -> BadgeVariant.NEUTRAL
                            }
                        )
                    }

                    HorizontalDivider(color = BorderLight)

                    PaymentSummaryRow(
                        "Gateway Provider",
                        "${payment?.gatewayProvider ?: "SANDBOX"} (Test Mode)"
                    )
                    PaymentSummaryRow(
                        "Transaction Reference",
                        payment?.transactionReference ?: if (isInitiating) "Generating..." else "Not created"
                    )
                    PaymentSummaryRow(
                        "Gateway Order ID",
                        payment?.gatewayOrderId ?: if (isInitiating) "Generating..." else "Not created"
                    )

                    if (booking.status == "PENDING_PAYMENT" && remainingSeconds != null) {
                        val secs = remainingSeconds!!.coerceAtLeast(0L)
                        val minsPart = secs / 60L
                        val secsPart = secs % 60L
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = if (isExpired) ErrorRed else RoyalBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isExpired) {
                                    "10-minute payment window expired."
                                } else {
                                    java.lang.String.format(java.util.Locale.US, "Hold expires in %02d:%02d", minsPart, secsPart)
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = if (isExpired) ErrorRed else RoyalBlue,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }

                    if (isInitiating) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = RoyalBlue)
                            Text(
                                text = "Creating unpaid payment order (booking stays PENDING_PAYMENT)...",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                            )
                        }
                    }
                }
            }

            // Failure / Cancelled / Expired Card
            val bannerError = when {
                !failureMessage.isNullOrBlank() -> failureMessage
                !payment?.failureReason.isNullOrBlank() -> payment?.failureReason
                isExpired -> "Payment deadline (10 minutes) expired. Reserved seats will be released."
                isCancelled -> booking.cancellationReason ?: "Booking was cancelled and seats were released."
                else -> null
            }
            if (bannerError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFFEF2F2))
                        .border(1.dp, Color(0xFFFCA5A5), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = ErrorRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = bannerError,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color(0xFFB91C1C),
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
            }

            // Primary & Secondary Controls
            if (canPayAdvance) {
                RideMitraButton(
                    text = "Pay Test Advance (${FareEstimate.formatCurrency(booking.advanceAmount)})",
                    onClick = onPayTestAdvance,
                    enabled = payment != null && !isVerifying && !isInitiating,
                    isLoading = isVerifying,
                    gradient = PrimaryGradient
                )

                if (payment == null) {
                    RideMitraOutlinedButton(
                        text = "Retry Create Sandbox Order",
                        onClick = onRetryInitiate,
                        enabled = !isInitiating && !isVerifying,
                        borderColor = RoyalBlue,
                        textColor = RoyalBlue
                    )
                }

                if (!isDriverAllocationRequest) {
                    RideMitraOutlinedButton(
                        text = "Simulate Payment Failure (Test)",
                        onClick = onSimulateFailure,
                        enabled = !isInitiating && !isVerifying,
                        borderColor = WarningAmber,
                        textColor = Color(0xFFB45309)
                    )
                }

                RideMitraOutlinedButton(
                    text = "Pay Later (Keep in My Rides)",
                    onClick = onPayLater,
                    enabled = !isVerifying,
                    borderColor = BorderLight,
                    textColor = TextPrimary
                )

                RideMitraOutlinedButton(
                    text = if (isDriverAllocationRequest) "Cancel Ride Request" else "Cancel Booking & Release Seats",
                    onClick = { showCancelConfirmDialog = true },
                    enabled = !isVerifying,
                    borderColor = Color(0xFFFCA5A5),
                    textColor = ErrorRed
                )
            } else if (!isInitiating && booking.status != "CONFIRMED") {
                RideMitraButton(
                    text = "Search Other Rides",
                    onClick = onSearchRides,
                    gradient = PrimaryGradient
                )
                RideMitraOutlinedButton(
                    text = "Back to My Rides",
                    onClick = onPayLater,
                    borderColor = BorderLight,
                    textColor = TextPrimary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showCancelConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showCancelConfirmDialog = false },
            title = { Text("Cancel ${booking.bookingReference}?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Your advance payment has not been verified yet. Cancelling now immediately releases your reserved seats and luggage.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelConfirmDialog = false
                        onCancelBooking()
                    }
                ) {
                    Text("Cancel Booking", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirmDialog = false }) {
                    Text("Keep Pending")
                }
            }
        )
    }
}

@Composable
private fun PaymentSummaryRow(
    label: String,
    value: String,
    bold: Boolean = false,
    highlightColor: Color? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = if (bold) TextPrimary else TextSecondary,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
            )
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                color = highlightColor ?: if (bold) PrimaryNavy else TextPrimary,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
            )
        )
    }
}

private fun computeRemainingSeconds(expiresAtIso: String): Long? {
    return try {
        val exp = Instant.parse(expiresAtIso)
        Duration.between(Instant.now(), exp).seconds
    } catch (_: Exception) {
        null
    }
}
