package com.ridemitra.app.ui.screens.passenger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridemitra.app.data.remote.dto.RideMatchItemResponse
import com.ridemitra.app.data.remote.dto.RideMatchResponse
import com.ridemitra.app.domain.model.Airport
import com.ridemitra.app.domain.pricing.AirportPricingEngine
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.ridemitra.app.domain.model.CoPassenger
import com.ridemitra.app.domain.model.Destination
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
import com.ridemitra.app.ui.theme.HeroTealGradient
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
 * Screen 12: Matching Results Screen.
 * Displays evaluated matches:
 * - Shared Pool: Verified co-passengers with flight #, drop locality, detour impact.
 * - If no pool compatible, clearly offers Solo Ride with 10% platform promotional discount.
 */
@Composable
fun MatchingResultsScreen(
    airport: Airport,
    destination: Destination,
    rideType: RideOptionType,
    fareEstimate: FareEstimate,
    onProceedToVehicleDetails: () -> Unit,
    onSwitchToSoloAlternative: () -> Unit,
    onBackClick: () -> Unit,
    backendMatches: RideMatchResponse? = null,
    selectedMatchItem: RideMatchItemResponse? = null,
    onSelectMatchItem: (RideMatchItemResponse) -> Unit = {},
    matchErrorMessage: String? = null,
    onRetryMatching: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val allBackendItems = remember(backendMatches) {
        if (backendMatches == null) emptyList()
        else backendMatches.matches + backendMatches.alternatives
    }
    val usingBackend = backendMatches != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        RideMitraHeader(
            title = "12. Matching Results",
            subtitle = if (rideType == RideOptionType.SHARED_POOL) "Verified carpool co-traveler matched" else "Solo airport cab reserved",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp)
        ) {
            if (usingBackend) {
                if (!matchErrorMessage.isNullOrBlank()) {
                    RideMitraCard(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        backgroundColor = Color(0xFFFEF2F2),
                        borderColor = Color(0xFFFECACA),
                        elevation = 1.dp
                    ) {
                        Text(
                            text = matchErrorMessage,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color(0xFFDC2626),
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }

                if (allBackendItems.isEmpty()) {
                    val split2 = AirportPricingEngine.calculateFare(
                        distanceKm = destination.distanceKm,
                        durationMinutes = destination.estimatedDurationMinutes,
                        rideType = RideOptionType.SHARED_POOL,
                        passengerCount = 1,
                        airportTollFee = airport.baseTollFee,
                        sharingPassengers = 2
                    )
                    val split3 = AirportPricingEngine.calculateFare(
                        distanceKm = destination.distanceKm,
                        durationMinutes = destination.estimatedDurationMinutes,
                        rideType = RideOptionType.SHARED_POOL,
                        passengerCount = 1,
                        airportTollFee = airport.baseTollFee,
                        sharingPassengers = 3
                    )

                    RideMitraCard(
                        modifier = Modifier.fillMaxWidth(),
                        elevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = "No Exact Matching Ride Available",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryNavy
                                )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = backendMatches?.summaryMessage
                                    ?: "No eligible scheduled rides matched ${airport.code} → ${destination.name} for your timing and luggage preferences.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                            )

                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = BorderLight)
                            Spacer(modifier = Modifier.height(12.dp))

                            if (rideType == RideOptionType.SOLO_RIDE) {
                                val soloEst = AirportPricingEngine.calculateFare(
                                    distanceKm = destination.distanceKm,
                                    durationMinutes = destination.estimatedDurationMinutes,
                                    rideType = RideOptionType.SOLO_RIDE,
                                    passengerCount = 1,
                                    airportTollFee = airport.baseTollFee
                                )
                                Text(
                                    text = "Estimated Dedicated Solo Ride Price",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = TealAccent
                                    )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Original Route Estimate: ${FareEstimate.formatCurrency(soloEst.originalFare)} • SOLO10 (-10%): -${FareEstimate.formatCurrency(soloEst.discountAmount)}",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFF0FDF4))
                                        .border(1.dp, Color(0xFFBBF7D0), RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Estimated Solo Fare (SOLO10)",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                        )
                                        Text(
                                            text = "10% advance: ${FareEstimate.formatCurrency(soloEst.advanceDepositRequired)} • 90% drop: ${FareEstimate.formatCurrency(soloEst.remainingBalancePayable)}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                                        )
                                    }
                                    Text(
                                        text = FareEstimate.formatCurrency(soloEst.finalEstimatedFare),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = TealAccent)
                                    )
                                }
                            } else {
                                Text(
                                    text = "Explore Estimated Shared Ride Prices",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = RoyalBlue
                                    )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Route Total Estimate: ${FareEstimate.formatCurrency(split2.totalSharedTripFare)} (${destination.distanceKm} km)",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = PrimaryNavy,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFF8FAFC))
                                        .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "2 Passengers Sharing",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                        )
                                        Text(
                                            text = "10% advance: ${FareEstimate.formatCurrency(split2.advanceDepositRequired)} • 90% drop: ${FareEstimate.formatCurrency(split2.remainingBalancePayable)}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                                        )
                                    }
                                    Text(
                                        text = "${FareEstimate.formatCurrency(split2.finalEstimatedFare)}/person",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = RoyalBlue)
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFF8FAFC))
                                        .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "3 Passengers Sharing",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                        )
                                        Text(
                                            text = "10% advance: ${FareEstimate.formatCurrency(split3.advanceDepositRequired)} • 90% drop: ${FareEstimate.formatCurrency(split3.remainingBalancePayable)}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                                        )
                                    }
                                    Text(
                                        text = "${FareEstimate.formatCurrency(split3.finalEstimatedFare)}/person",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = TealAccent)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Note: Approximate estimated prices only — not confirmed booking prices. Booking and payment require an eligible driver's scheduled ride.",
                                style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB45309))
                            )

                            Spacer(modifier = Modifier.height(14.dp))
                            RideMitraButton(
                                text = "Retry Matching",
                                onClick = onRetryMatching,
                                gradient = PrimaryGradient
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (rideType == RideOptionType.SHARED_POOL) {
                                RideMitraOutlinedButton(
                                    text = "Try Solo Ride (10% SOLO10 Discount)",
                                    onClick = onSwitchToSoloAlternative,
                                    borderColor = TealAccent,
                                    textColor = TealAccent
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            RideMitraOutlinedButton(
                                text = "Adjust Preferences",
                                onClick = onBackClick,
                                borderColor = RoyalBlue,
                                textColor = RoyalBlue
                            )
                        }
                    }
                } else {
                    Text(
                        text = backendMatches?.summaryMessage ?: "${allBackendItems.size} ride(s) matched",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = PrimaryNavy,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                    allBackendItems.forEach { item ->
                        val ride = item.ride
                        val isSelected = selectedMatchItem?.ride?.rideId == ride.rideId
                        val formattedDep = try {
                            DateTimeFormatter.ofPattern("dd MMM, hh:mm a")
                                .withZone(ZoneId.systemDefault())
                                .format(Instant.parse(ride.departureTime))
                        } catch (_: Exception) {
                            ride.departureTime
                        }
                        RideMitraCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .clickable { onSelectMatchItem(item) },
                            borderColor = if (isSelected) RoyalBlue else BorderLight,
                            elevation = if (isSelected) 4.dp else 2.dp
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${ride.sourceAirportCode} (${ride.pickupTerminal}${ride.pickupPillar?.let { " • $it" } ?: ""}) → ${ride.destinationName}",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = PrimaryNavy
                                            )
                                        )
                                        Text(
                                            text = "${ride.destinationLocality} • Departs $formattedDep",
                                            style = MaterialTheme.typography.bodySmall.copy(color = RoyalBlue, fontWeight = FontWeight.Medium)
                                        )
                                        Text(
                                            text = "${ride.driverName} (${ride.driverAverageRating ?: 4.8}★) • ${ride.vehicleManufacturer} ${ride.vehicleModel} • ${ride.vehicleRegistrationNumber}",
                                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                        )
                                    }
                                    StatusBadge(
                                        text = "${item.matchQuality} (${item.matchScore.toInt()}%)",
                                        variant = if (item.matchQuality == "ALTERNATIVE") BadgeVariant.WARNING else BadgeVariant.SUCCESS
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
                                        text = "${ride.availableSeats}/${ride.totalOfferedSeats} seats free • ${ride.availableLuggageBags} bags",
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                    )
                                    Text(
                                        text = "${FareEstimate.formatCurrency(ride.farePerPassenger)}/person",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = RoyalBlue
                                        )
                                    )
                                }
                                if (item.matchReasons.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = item.matchReasons.take(2).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                RideMitraButton(
                                    text = "View Ride & Book",
                                    onClick = {
                                        onSelectMatchItem(item)
                                        onProceedToVehicleDetails()
                                    },
                                    gradient = PrimaryGradient,
                                    trailingIcon = Icons.AutoMirrored.Filled.ArrowForward
                                )
                            }
                        }
                    }
                }
                return@Column
            }

            // Status Header Banner
            RideMitraCard(
                modifier = Modifier.fillMaxWidth(),
                backgroundColor = if (rideType == RideOptionType.SHARED_POOL) Color(0xFFEFF6FF) else Color(0xFFF0FDF4),
                borderColor = if (rideType == RideOptionType.SHARED_POOL) Color(0xFFBFDBFE) else Color(0xFFBBF7D0),
                elevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AirportIconBadge(
                            icon = if (rideType == RideOptionType.SHARED_POOL) Icons.Default.Group else Icons.Default.DirectionsCar,
                            size = 40.dp,
                            iconSize = 20.dp,
                            tint = if (rideType == RideOptionType.SHARED_POOL) RoyalBlue else SuccessGreen,
                            background = if (rideType == RideOptionType.SHARED_POOL) Color(0xFFDBEAFE) else Color(0xFFDCFCE7)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (rideType == RideOptionType.SHARED_POOL) "Shared Match Confirmed" else "Dedicated Solo Cab Ready",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryNavy
                                )
                            )
                            Text(
                                text = "Departure from ${airport.defaultTerminal}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }

                    StatusBadge(
                        text = if (rideType == RideOptionType.SHARED_POOL) "1 MATCH" else "10% PROMO",
                        variant = if (rideType == RideOptionType.SHARED_POOL) BadgeVariant.ROYAL else BadgeVariant.TEAL
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (rideType == RideOptionType.SHARED_POOL) {
                // Matched Co-passenger Card
                Text(
                    text = "Matched Co-Passenger",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = PrimaryNavy
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFDBEAFE)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = RoyalBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Ananya Sharma",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                    )
                                    Text(
                                        text = "Arrived on flight 6E-204",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    )
                                }
                            }

                            StatusBadge(text = "+8m detour", variant = BadgeVariant.TEAL)
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = BorderLight)
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Co-Rider Drop Location:",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                                )
                                Text(
                                    text = "Along expressway corridor",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Luggage Compatibility:",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                                )
                                Text(
                                    text = "1 Cabin Bag (Verified)",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = SuccessGreen
                                    )
                                )
                            }
                        }
                    }
                }
            } else {
                // Solo Option Card
                Text(
                    text = "Solo Cab Allocation",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = PrimaryNavy
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                RideMitraCard(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = 2.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Direct Private Airport Transfer",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = PrimaryNavy
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Zero detour guarantee with direct route navigation from airport terminal.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "10% Platform Promotional Discount:",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F8C7B)
                                )
                            )
                            Text(
                                text = "- ₹${fareEstimate.roundedDiscountAmount}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F8C7B)
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Capacity & Rules Guarantee
            RideMitraCard(
                modifier = Modifier.fillMaxWidth(),
                backgroundColor = Color(0xFFF8FAFC),
                borderColor = BorderLight,
                elevation = 1.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Strict N-1 Seat Rule enforced: Middle seat kept empty for passenger luggage and comfort.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Primary CTA: View Driver & Vehicle Details
            RideMitraButton(
                text = "View Assigned Driver & Vehicle",
                onClick = onProceedToVehicleDetails,
                gradient = PrimaryGradient,
                trailingIcon = Icons.AutoMirrored.Filled.ArrowForward
            )

            // Fallback / Alternative Toggle if currently in Shared Pool
            if (rideType == RideOptionType.SHARED_POOL) {
                Spacer(modifier = Modifier.height(10.dp))
                RideMitraOutlinedButton(
                    text = "Prefer Solo Ride Instead? (10% Off)",
                    onClick = onSwitchToSoloAlternative,
                    borderColor = TealAccent,
                    textColor = Color(0xFF0F8C7B)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
