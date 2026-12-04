package com.ridemitra.app.ui.screens.driver.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.ridemitra.app.data.remote.dto.DriverBookingSummaryResponse
import com.ridemitra.app.data.remote.dto.DriverRideResponse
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

/**
 * Scheduled-ride management screen connected to Spring Boot DriverRideController and DriverBookingController.
 */
@Composable
fun DriverScheduledRidesScreen(
    rides: List<DriverRideResponse>,
    rideBookingsMap: Map<Long, List<DriverBookingSummaryResponse>>,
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
    modifier: Modifier = Modifier
) {
    var showPublishDialog by remember { mutableStateOf(false) }
    var cancelTargetRideId by remember { mutableStateOf<Long?>(null) }
    var cancelReason by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        RideMitraHeader(
            title = "Scheduled Airport Rides",
            subtitle = "${rides.size} ride(s) synced with backend",
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PrimaryNavy)
                }
            }
        )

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
        var airportCode by remember { mutableStateOf("DEL") }
        var terminal by remember { mutableStateOf("Terminal 3") }
        var pillar by remember { mutableStateOf("Pillar 14B") }
        var destinationName by remember { mutableStateOf("DLF Cyber City") }
        var locality by remember { mutableStateOf("Gurugram") }
        var seatsText by remember { mutableStateOf(maxAllowedSeats.coerceIn(1, 3).toString()) }
        var luggageText by remember { mutableStateOf("2") }
        var fareText by remember { mutableStateOf("500") }
        var departureMinsText by remember { mutableStateOf("90") }

        AlertDialog(
            onDismissRequest = { showPublishDialog = false },
            title = { Text("Publish Airport Ride", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = airportCode, onValueChange = { airportCode = it }, label = { Text("Airport Code (e.g. DEL)") }, singleLine = true)
                    OutlinedTextField(value = terminal, onValueChange = { terminal = it }, label = { Text("Pickup Terminal") }, singleLine = true)
                    OutlinedTextField(value = pillar, onValueChange = { pillar = it }, label = { Text("Pickup Pillar") }, singleLine = true)
                    OutlinedTextField(value = destinationName, onValueChange = { destinationName = it }, label = { Text("Destination") }, singleLine = true)
                    OutlinedTextField(value = locality, onValueChange = { locality = it }, label = { Text("Locality") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = seatsText,
                            onValueChange = { seatsText = it },
                            label = { Text("Seats (1-$maxAllowedSeats)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = luggageText,
                            onValueChange = { luggageText = it },
                            label = { Text("Bags") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = fareText,
                            onValueChange = { fareText = it },
                            label = { Text("Fare/Seat (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = departureMinsText,
                            onValueChange = { departureMinsText = it },
                            label = { Text("In (mins)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isPublishing,
                    onClick = {
                        onPublishRide(
                            airportCode,
                            "$airportCode Airport",
                            terminal,
                            pillar,
                            destinationName,
                            locality,
                            departureMinsText.toLongOrNull() ?: 60L,
                            (seatsText.toIntOrNull() ?: 1).coerceIn(1, maxAllowedSeats.coerceAtLeast(1)),
                            (luggageText.toIntOrNull() ?: 2).coerceIn(0, 6),
                            fareText.toDoubleOrNull() ?: 500.0,
                            null
                        )
                        showPublishDialog = false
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
