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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.ridemitra.app.data.remote.dto.PassengerRideSearchResponse
import com.ridemitra.app.domain.model.Airport
import com.ridemitra.app.domain.model.DriverVehicleInfo
import com.ridemitra.app.domain.model.FareEstimate
import com.ridemitra.app.domain.model.RideOptionType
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
import com.ridemitra.app.ui.theme.PrimaryGradient
import com.ridemitra.app.ui.theme.PrimaryNavy
import com.ridemitra.app.ui.theme.RoyalBlue
import com.ridemitra.app.ui.theme.SuccessGreen
import com.ridemitra.app.ui.theme.SurfaceVariantLight
import com.ridemitra.app.ui.theme.TealAccent
import com.ridemitra.app.ui.theme.TextMuted
import com.ridemitra.app.ui.theme.TextPrimary
import com.ridemitra.app.ui.theme.TextSecondary

/**
 * Screen 13: Driver and Vehicle Details Screen.
 * Displays assigned independent commercial airport driver, vehicle license, rating,
 * terminal pickup pillar, and explicit N-1 seat capacity verification.
 */
@Composable
fun DriverVehicleDetailsScreen(
    airport: Airport,
    pickupPillar: String,
    driverInfo: DriverVehicleInfo,
    onProceedToFareBreakdown: () -> Unit,
    onBackClick: () -> Unit,
    selectedRide: PassengerRideSearchResponse? = null,
    fareEstimate: FareEstimate? = null,
    rideType: RideOptionType = RideOptionType.SHARED_POOL,
    isBookingInProgress: Boolean = false,
    errorMessage: String? = null,
    onViewItemizedFare: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        RideMitraHeader(
            title = "13. Driver & Vehicle Details",
            subtitle = "Verified commercial airport taxi partner",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp)
        ) {
            // Driver Profile Card
            RideMitraCard(
                modifier = Modifier.fillMaxWidth(),
                elevation = 3.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFDBEAFE)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = RoyalBlue,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = driverInfo.driverName,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Verified",
                                        tint = TealAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "${driverInfo.rating}★ • ${selectedRide?.driverCompletedRidesCount?.let { "$it Completed Rides" } ?: "Verified Airport Driver"}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = TextSecondary,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 11.sp
                                        )
                                    )
                                }
                            }
                        }

                        StatusBadge(text = "VERIFIED", variant = BadgeVariant.TEAL)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = BorderLight)
                    Spacer(modifier = Modifier.height(14.dp))

                    // Vehicle Specifications
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AirportIconBadge(
                                icon = Icons.Default.DirectionsCar,
                                size = 40.dp,
                                iconSize = 20.dp,
                                tint = PrimaryNavy,
                                background = SurfaceVariantLight
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = driverInfo.vehicleModel,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryNavy
                                    )
                                )
                                Text(
                                    text = "Plate: ${driverInfo.vehicleNumber}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = TextSecondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }

                        StatusBadge(
                            text = "COMMERCIAL CAB",
                            variant = BadgeVariant.ROYAL
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Explicit Strict N-1 Capacity Verification Card
            RideMitraCard(
                modifier = Modifier.fillMaxWidth(),
                backgroundColor = Color(0xFFF0FDF4),
                borderColor = Color(0xFFBBF7D0),
                elevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = SuccessGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Strict N-1 Capacity Compliance Verified",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF166534)
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "• Vehicle registered capacity: ${driverInfo.vehicleTotalCapacity} seats (excl. driver)\n• Maximum allowed RideMitra passengers: ${driverInfo.allowedPassengerCapacity} riders\n• Reserved empty seat guaranteed for comfort and airport luggage.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color(0xFF15803D),
                            lineHeight = 18.sp,
                            fontSize = 11.sp
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Pickup Pillar Guide Card
            RideMitraCard(
                modifier = Modifier.fillMaxWidth(),
                elevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Designated Airport Meeting Pillar",
                                style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                            )
                            Text(
                                text = pickupPillar,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = RoyalBlue
                                )
                            )
                            Text(
                                text = "${airport.name} • ${airport.defaultTerminal}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            )
                        }

                        AirportIconBadge(
                            icon = Icons.Default.NearMe,
                            size = 36.dp,
                            iconSize = 18.dp,
                            tint = RoyalBlue,
                            background = Color(0xFFDBEAFE)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Follow airport terminal signs towards Commercial App Cabs / Carpool Zone.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    )
                }
            }

            if (selectedRide != null && fareEstimate != null) {
                val istDep = try {
                    DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a 'IST'")
                        .withZone(ZoneId.of("Asia/Kolkata"))
                        .format(Instant.parse(selectedRide.departureTime))
                } catch (_: Exception) {
                    selectedRide.departureTime
                }
                Spacer(modifier = Modifier.height(16.dp))
                RideMitraCard(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = 2.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Ride & Fare Summary (${if (rideType == RideOptionType.SOLO_RIDE) "SOLO_RIDE" else "SHARED_POOL"})",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = PrimaryNavy
                            )
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${airport.name} (${selectedRide.sourceAirportCode}) • ${selectedRide.pickupTerminal}${selectedRide.pickupPillar?.let { " • $it" } ?: ""}",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Destination: ${selectedRide.destinationName}, ${selectedRide.destinationLocality}",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextPrimary, fontWeight = FontWeight.Medium)
                        )
                        Text(
                            text = "Departure: $istDep",
                            style = MaterialTheme.typography.bodySmall.copy(color = RoyalBlue, fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Seats available: ${selectedRide.availableSeats}/${selectedRide.totalOfferedSeats} • Luggage capacity: ${selectedRide.availableLuggageBags} bags",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = BorderLight)
                        Spacer(modifier = Modifier.height(8.dp))
                        if (fareEstimate.isSolo) {
                            Text(
                                text = "Original Solo Fare: ${FareEstimate.formatCurrency(fareEstimate.originalFare)} • SOLO10 (-10%): -${FareEstimate.formatCurrency(fareEstimate.discountAmount)}",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                            )
                            Text(
                                text = "Discounted Passenger Fare: ${FareEstimate.formatCurrency(fareEstimate.finalEstimatedFare)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                            )
                        } else {
                            Text(
                                text = "Total Ride Fare: ${FareEstimate.formatCurrency(fareEstimate.totalSharedTripFare)} • Your Individual Fare: ${FareEstimate.formatCurrency(fareEstimate.finalEstimatedFare)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "10% Advance Now: ${FareEstimate.formatCurrency(fareEstimate.advanceDepositRequired)} • Remaining 90%: ${FareEstimate.formatCurrency(fareEstimate.remainingBalancePayable)}",
                            style = MaterialTheme.typography.bodySmall.copy(color = SuccessGreen, fontWeight = FontWeight.SemiBold)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Policy: Cancel >60m before departure for 5% refund (${FareEstimate.formatCurrency(fareEstimate.eligibleCancellationRefund)}); ≤60m is non-refundable.",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(16.dp))
                RideMitraCard(modifier = Modifier.fillMaxWidth(), elevation = 2.dp) {
                    Text(
                        text = "No eligible scheduled ride selected. Go back and pick an available ride before booking.",
                        style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFB45309), fontWeight = FontWeight.SemiBold)
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color(0xFFDC2626),
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (isBookingInProgress) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = PrimaryNavy)
                }
            } else if (selectedRide != null && selectedRide.rideId > 0L) {
                RideMitraButton(
                    text = "PROCEED TO BOOK",
                    onClick = onProceedToFareBreakdown,
                    gradient = PrimaryGradient,
                    trailingIcon = Icons.AutoMirrored.Filled.ArrowForward
                )
                if (onViewItemizedFare != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    RideMitraOutlinedButton(
                        text = "View Itemized Fare Breakdown",
                        onClick = onViewItemizedFare,
                        borderColor = RoyalBlue,
                        textColor = RoyalBlue
                    )
                }
            } else {
                RideMitraOutlinedButton(
                    text = "Back to Matching Results",
                    onClick = onBackClick,
                    borderColor = RoyalBlue,
                    textColor = RoyalBlue
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
