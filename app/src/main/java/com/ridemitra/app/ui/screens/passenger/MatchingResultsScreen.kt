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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.ridemitra.app.domain.model.Destination
import com.ridemitra.app.domain.model.FareEstimate
import com.ridemitra.app.domain.model.RideOptionType
import com.ridemitra.app.domain.model.RidePreferences
import com.ridemitra.app.domain.pricing.AirportPricingEngine
import com.ridemitra.app.ui.viewmodel.PassengerViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.ridemitra.app.ui.components.BadgeVariant
import com.ridemitra.app.ui.components.RideMitraButton
import com.ridemitra.app.ui.components.RideMitraCard
import com.ridemitra.app.ui.components.RideMitraHeader
import com.ridemitra.app.ui.components.RideMitraOutlinedButton
import com.ridemitra.app.ui.components.StatusBadge
import com.ridemitra.app.ui.theme.BackgroundLight
import com.ridemitra.app.ui.theme.BorderLight
import com.ridemitra.app.ui.theme.PrimaryGradient
import com.ridemitra.app.ui.theme.PrimaryNavy
import com.ridemitra.app.ui.theme.RoyalBlue
import com.ridemitra.app.ui.theme.TealAccent
import com.ridemitra.app.ui.theme.TextMuted
import com.ridemitra.app.ui.theme.TextSecondary

private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
private val IST_DEPARTURE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM, hh:mm a 'IST'")

private fun formatIstDeparture(isoTimestamp: String): String {
    return try {
        IST_DEPARTURE_FORMATTER.withZone(IST_ZONE).format(Instant.parse(isoTimestamp))
    } catch (_: Exception) {
        isoTimestamp
    }
}

/**
 * Screen 12: Matching Results Screen.
 * Displays actual backend-matched eligible rides or, when none match,
 * clearly separated route estimates with exact exclusion reasons and retry/preference actions.
 */
@Composable
fun MatchingResultsScreen(
    airport: Airport,
    destination: Destination,
    rideType: RideOptionType,
    fareEstimate: FareEstimate,
    onProceedToVehicleDetails: () -> Unit,
    onSwitchToSoloAlternative: () -> Unit,
    onSwitchToSharedAlternative: () -> Unit = {},
    onBackClick: () -> Unit,
    backendMatches: RideMatchResponse? = null,
    selectedMatchItem: RideMatchItemResponse? = null,
    onSelectMatchItem: (RideMatchItemResponse) -> Unit = {},
    matchErrorMessage: String? = null,
    onRetryMatching: () -> Unit = {},
    pickupTerminal: String = airport.defaultTerminal,
    pickupPillar: String = airport.pickupPillars.firstOrNull() ?: "Arrival Pillar",
    preferences: RidePreferences = RidePreferences(rideType = rideType),
    isCreatingRequest: Boolean = false,
    onBookAirportRequest: (sharingPassengerCount: Int) -> Unit = {},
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
                    var selectedSharingCount by remember(rideType, preferences.passengerCount) {
                        mutableIntStateOf(
                            if (rideType == RideOptionType.SOLO_RIDE) 1
                            else if (preferences.passengerCount >= 3) 3 else 2
                        )
                    }
                    val split2 = AirportPricingEngine.calculateFare(
                        distanceKm = destination.distanceKm,
                        durationMinutes = destination.estimatedDurationMinutes,
                        rideType = RideOptionType.SHARED_POOL,
                        passengerCount = preferences.passengerCount,
                        airportTollFee = airport.baseTollFee,
                        sharingPassengers = 2
                    )
                    val split3 = AirportPricingEngine.calculateFare(
                        distanceKm = destination.distanceKm,
                        durationMinutes = destination.estimatedDurationMinutes,
                        rideType = RideOptionType.SHARED_POOL,
                        passengerCount = preferences.passengerCount,
                        airportTollFee = airport.baseTollFee,
                        sharingPassengers = 3
                    )
                    val requestedTravelIst = remember(preferences) {
                        formatIstDeparture(
                            PassengerViewModel.resolvePreferredDepartureInstant(preferences).toString()
                        )
                    }

                    RideMitraCard(
                        modifier = Modifier.fillMaxWidth(),
                        elevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = "No matching driver currently available. You can still request your airport ride.",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryNavy
                                )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = backendMatches?.summaryMessage
                                    ?: "No pre-scheduled rides matched ${airport.code} → ${destination.name}, but eligible verified drivers can accept an on-demand airport request.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                            )

                            val reasons = backendMatches?.noMatchReasons.orEmpty()
                            if (reasons.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Why no scheduled ride matched:",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryNavy
                                    )
                                )
                                reasons.forEach { reason ->
                                    Text(
                                        text = "• $reason",
                                        style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = BorderLight)
                            Spacer(modifier = Modifier.height(10.dp))

                            // Requested Airport Trip Details Summary
                            Text(
                                text = "YOUR AIRPORT RIDE DETAILS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = RoyalBlue,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Airport: ${airport.name} (${airport.code})",
                                style = MaterialTheme.typography.bodySmall.copy(color = PrimaryNavy, fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Pickup: $pickupTerminal • $pickupPillar",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                            )
                            Text(
                                text = "Destination: ${destination.name}, ${destination.locality}",
                                style = MaterialTheme.typography.bodySmall.copy(color = PrimaryNavy, fontWeight = FontWeight.Medium)
                            )
                            Text(
                                text = "Travel Date & Time: $requestedTravelIst",
                                style = MaterialTheme.typography.bodySmall.copy(color = RoyalBlue, fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Passengers: ${preferences.passengerCount} • Luggage: ${preferences.luggage.label}",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                            )

                            Spacer(modifier = Modifier.height(12.dp))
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
                                    text = "ESTIMATED FARE (NOT A CONFIRMED DRIVER RIDE) • SOLO_RIDE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = TealAccent
                                    )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Original Fare: ${FareEstimate.formatCurrency(soloEst.originalFare)} • SOLO10 (-10%): -${FareEstimate.formatCurrency(soloEst.discountAmount)}",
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Estimated Total Solo Fare (SOLO10)",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                        )
                                        Text(
                                            text = "10% advance: ${FareEstimate.formatCurrency(soloEst.advanceDepositRequired)} • 90% remaining: ${FareEstimate.formatCurrency(soloEst.remainingBalancePayable)}",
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
                                    text = "ESTIMATED FARE (NOT A CONFIRMED DRIVER RIDE) • SHARED_POOL",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = RoyalBlue
                                    )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Estimated Total Trip Fare: ${FareEstimate.formatCurrency(split2.totalSharedTripFare)} (${destination.distanceKm} km)",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = PrimaryNavy,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Text(
                                    text = "Select 2 or 3 passenger share estimate below:",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                val active2 = selectedSharingCount == 2
                                val perRider2 = AirportPricingEngine.calculateSharedSplit(split2.totalSharedTripFare, 2).perPassengerFare
                                val totalForSeats2 = AirportPricingEngine.round2(perRider2 * preferences.passengerCount.coerceAtMost(2))
                                val adv2 = AirportPricingEngine.round2(totalForSeats2 * 0.10)
                                val rem2 = AirportPricingEngine.round2(totalForSeats2 - adv2)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active2) Color(0xFFEFF6FF) else Color(0xFFF8FAFC))
                                        .border(if (active2) 2.dp else 1.dp, if (active2) RoyalBlue else BorderLight, RoundedCornerShape(10.dp))
                                        .clickable { selectedSharingCount = 2 }
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "2 PASSENGERS SHARING ${if (active2) "(Selected)" else ""}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                        )
                                        Text(
                                            text = "Est. total (${preferences.passengerCount} seat): ${FareEstimate.formatCurrency(totalForSeats2)} • 10% adv: ${FareEstimate.formatCurrency(adv2)} • 90% rem: ${FareEstimate.formatCurrency(rem2)}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                                        )
                                    }
                                    Text(
                                        text = "${FareEstimate.formatCurrency(perRider2)}/person",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = RoyalBlue)
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                val active3 = selectedSharingCount == 3
                                val perRider3 = AirportPricingEngine.calculateSharedSplit(split3.totalSharedTripFare, 3).perPassengerFare
                                val totalForSeats3 = if (preferences.passengerCount >= 3) split3.totalSharedTripFare else AirportPricingEngine.round2(perRider3 * preferences.passengerCount)
                                val adv3 = AirportPricingEngine.round2(totalForSeats3 * 0.10)
                                val rem3 = AirportPricingEngine.round2(totalForSeats3 - adv3)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active3) Color(0xFFF0FDF4) else Color(0xFFF8FAFC))
                                        .border(if (active3) 2.dp else 1.dp, if (active3) TealAccent else BorderLight, RoundedCornerShape(10.dp))
                                        .clickable { selectedSharingCount = 3 }
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "3 PASSENGERS SHARING ${if (active3) "(Selected)" else ""}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                        )
                                        Text(
                                            text = "Est. total (${preferences.passengerCount} seat): ${FareEstimate.formatCurrency(totalForSeats3)} • 10% adv: ${FareEstimate.formatCurrency(adv3)} • 90% rem: ${FareEstimate.formatCurrency(rem3)}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                                        )
                                    }
                                    Text(
                                        text = "${FareEstimate.formatCurrency(perRider3)}/person",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = TealAccent)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Estimated prices are approximate estimates and NOT confirmed driver rides. After paying the 10% advance, your request stays in DRIVER_ALLOCATION_PENDING until an eligible driver accepts (full advance refund if unassigned before timeout).",
                                style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB45309), fontWeight = FontWeight.SemiBold)
                            )

                            Spacer(modifier = Modifier.height(14.dp))
                            RideMitraButton(
                                text = "BOOK AIRPORT RIDE",
                                onClick = {
                                    val count = if (rideType == RideOptionType.SOLO_RIDE) 1 else selectedSharingCount
                                    onBookAirportRequest(count)
                                },
                                enabled = !isCreatingRequest,
                                isLoading = isCreatingRequest,
                                gradient = PrimaryGradient,
                                trailingIcon = Icons.AutoMirrored.Filled.ArrowForward
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            RideMitraOutlinedButton(
                                text = "Retry Matching",
                                onClick = onRetryMatching,
                                borderColor = RoyalBlue,
                                textColor = RoyalBlue
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (rideType == RideOptionType.SHARED_POOL) {
                                RideMitraOutlinedButton(
                                    text = "Try Solo Ride (10% SOLO10 Discount)",
                                    onClick = onSwitchToSoloAlternative,
                                    borderColor = TealAccent,
                                    textColor = TealAccent
                                )
                            } else {
                                RideMitraOutlinedButton(
                                    text = "Try Shared Ride",
                                    onClick = onSwitchToSharedAlternative,
                                    borderColor = RoyalBlue,
                                    textColor = RoyalBlue
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            RideMitraOutlinedButton(
                                text = "Adjust Preferences",
                                onClick = onBackClick,
                                borderColor = BorderLight,
                                textColor = TextSecondary
                            )
                        }
                    }
                } else {
                    Text(
                        text = backendMatches?.summaryMessage ?: "${allBackendItems.size} eligible ride(s) matched",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = PrimaryNavy,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                    allBackendItems.forEach { item ->
                        val ride = item.ride
                        val isSelected = selectedMatchItem?.ride?.rideId == ride.rideId
                        val formattedDep = formatIstDeparture(ride.departureTime)
                        val isSoloOption = rideType == RideOptionType.SOLO_RIDE
                        val soloOrig = AirportPricingEngine.round2(ride.farePerPassenger * ride.totalOfferedSeats)
                        val soloFinal = AirportPricingEngine.round2(soloOrig * 0.90)
                        val priceLabel = if (isSoloOption) {
                            "${FareEstimate.formatCurrency(soloFinal)} (SOLO10 • orig ${FareEstimate.formatCurrency(soloOrig)})"
                        } else {
                            "${FareEstimate.formatCurrency(ride.farePerPassenger)}/person"
                        }
                        val qualityBadgeLabel = item.qualityLabel ?: item.matchQuality

                        RideMitraCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .clickable { if (ride.rideId > 0L) onSelectMatchItem(item) },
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
                                        text = "$qualityBadgeLabel (${item.matchScore.toInt()}%)",
                                        variant = if (item.matchQuality == "ALTERNATIVE" || qualityBadgeLabel.startsWith("Fair")) BadgeVariant.WARNING else BadgeVariant.SUCCESS
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider(color = BorderLight)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${ride.availableSeats}/${ride.totalOfferedSeats} seats free • ${ride.availableLuggageBags} bags",
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                    )
                                    Text(
                                        text = priceLabel,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = RoyalBlue
                                        )
                                    )
                                }
                                if (item.matchReasons.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = item.matchReasons.take(3).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                RideMitraButton(
                                    text = "VIEW RIDE & BOOK",
                                    onClick = {
                                        if (ride.rideId > 0L) {
                                            onSelectMatchItem(item)
                                            onProceedToVehicleDetails()
                                        }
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

            // Fallback when no backend response has been fetched yet (no hardcoded dummy rides)
            RideMitraCard(
                modifier = Modifier.fillMaxWidth(),
                elevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(
                        text = "No eligible matching ride found.",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = PrimaryNavy
                        )
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Search live scheduled airport rides from the backend to view eligible drivers and confirmed fares.",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Estimated prices are not confirmed rides. Booking is available only for actual eligible scheduled rides.",
                        style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB45309))
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    RideMitraButton(
                        text = "Retry Matching",
                        onClick = onRetryMatching,
                        gradient = PrimaryGradient
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    RideMitraOutlinedButton(
                        text = "Adjust Preferences",
                        onClick = onBackClick,
                        borderColor = RoyalBlue,
                        textColor = RoyalBlue
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
