package com.ridemitra.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ridemitra.app.data.remote.ApiResult
import com.ridemitra.app.data.remote.NetworkModule
import com.ridemitra.app.data.remote.api.DriverApi
import com.ridemitra.app.data.remote.dto.CancelRideRequest
import com.ridemitra.app.data.remote.dto.CreateRideRequest
import com.ridemitra.app.data.remote.dto.DriverAvailabilityRequest
import com.ridemitra.app.data.remote.dto.DriverAvailableRequestResponse
import com.ridemitra.app.data.remote.dto.DriverBookingSummaryResponse
import com.ridemitra.app.data.remote.dto.DriverLicenseRequest
import com.ridemitra.app.data.remote.dto.DriverLicenseResponse
import com.ridemitra.app.data.remote.dto.DriverProfileResponse
import com.ridemitra.app.data.remote.dto.DriverRideResponse
import com.ridemitra.app.data.remote.dto.DriverVerificationStatusResponse
import com.ridemitra.app.data.remote.dto.RejectRideRequestPayload
import com.ridemitra.app.data.remote.dto.UpdateDriverProfileRequest
import com.ridemitra.app.data.remote.dto.UpdateRideSeatsRequest
import com.ridemitra.app.data.remote.dto.UpdateRideStatusRequest
import com.ridemitra.app.data.remote.dto.VehicleRequest
import com.ridemitra.app.data.remote.dto.VehicleResponse
import com.ridemitra.app.data.remote.safeApiCall
import com.ridemitra.app.domain.model.DriverApplication
import com.ridemitra.app.domain.model.DriverIdentityDocs
import com.ridemitra.app.domain.model.DriverLicenseInfo
import com.ridemitra.app.domain.model.DriverPersonalInfo
import com.ridemitra.app.domain.model.DriverVerificationStatus
import com.ridemitra.app.domain.model.VehicleDetails
import com.ridemitra.app.domain.model.VehicleRegulatoryDocs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class DriverUiState(
    val isLoading: Boolean = false,
    val profile: DriverProfileResponse? = null,
    val verification: DriverVerificationStatusResponse? = null,
    val license: DriverLicenseResponse? = null,
    val vehicle: VehicleResponse? = null,
    val rides: List<DriverRideResponse> = emptyList(),
    val allBookings: List<DriverBookingSummaryResponse> = emptyList(),
    val availableRideRequests: List<DriverAvailableRequestResponse> = emptyList(),
    val processingRequestId: Long? = null,
    val selectedRideBookings: Map<Long, List<DriverBookingSummaryResponse>> = emptyMap(),
    val isPublishingRide: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
) {
    fun toDomainApplication(): DriverApplication {
        val statusEnum = try {
            DriverVerificationStatus.valueOf(
                (verification?.verificationStatus ?: profile?.verificationStatus ?: "NOT_SUBMITTED").uppercase()
            )
        } catch (_: Exception) {
            DriverVerificationStatus.NOT_SUBMITTED
        }

        val personal = DriverPersonalInfo(
            fullName = profile?.fullName.orEmpty(),
            mobileNumber = profile?.phoneNumber.orEmpty(),
            isMobileVerified = true,
            email = profile?.email.orEmpty(),
            isEmailVerified = true,
            dateOfBirth = formatIsoToDisplayDate(profile?.dateOfBirth),
            residentialAddress = profile?.residentialAddress.orEmpty(),
            emergencyContactName = profile?.emergencyContactName.orEmpty(),
            emergencyContactNumber = profile?.emergencyContactPhone.orEmpty()
        )
        val identity = DriverIdentityDocs(
            panNumberMasked = profile?.panNumberMasked.orEmpty()
        )
        val licenseInfo = DriverLicenseInfo(
            licenseNumber = license?.licenseNumber.orEmpty(),
            licenseFrontUri = license?.licenseFrontDocumentUrl.orEmpty(),
            licenseBackUri = license?.licenseBackDocumentUrl.orEmpty(),
            issueDate = formatIsoToDisplayDate(license?.licenseIssueDate),
            expiryDate = formatIsoToDisplayDate(license?.licenseExpiryDate),
            licenseCategory = license?.licenseCategory ?: "LMV-TR",
            isExpiryValid = !(license?.expired ?: false)
        )
        val vehicleDetails = if (vehicle != null) {
            VehicleDetails(
                registrationNumber = vehicle.registrationNumber,
                manufacturer = vehicle.manufacturer,
                model = vehicle.model,
                manufacturingYear = vehicle.manufacturingYear.toString(),
                vehicleCategory = vehicle.vehicleCategory,
                passengerCapacityExclDriver = vehicle.passengerCapacityExclDriver,
                luggageCapacityBags = vehicle.luggageCapacityBags,
                vehicleFrontUri = vehicle.vehicleFrontImageUrl.orEmpty(),
                vehicleRearUri = vehicle.vehicleRearImageUrl.orEmpty()
            )
        } else {
            VehicleDetails()
        }
        val vehicleDocs = if (vehicle != null) {
            VehicleRegulatoryDocs(
                rcNumber = vehicle.rcNumber,
                rcDocUri = vehicle.rcDocumentUrl.orEmpty(),
                insurancePolicyNumber = vehicle.insurancePolicyNumber,
                insuranceExpiryDate = formatIsoToDisplayDate(vehicle.insuranceExpiryDate),
                insuranceDocUri = vehicle.insuranceDocumentUrl.orEmpty(),
                pucExpiryDate = formatIsoToDisplayDate(vehicle.pucExpiryDate),
                pucDocUri = vehicle.pucDocumentUrl.orEmpty(),
                fitnessExpiryDate = formatIsoToDisplayDate(vehicle.fitnessExpiryDate),
                fitnessDocUri = vehicle.fitnessDocumentUrl.orEmpty(),
                commercialPermitExpiryDate = formatIsoToDisplayDate(vehicle.commercialPermitExpiryDate),
                commercialPermitUri = vehicle.commercialPermitDocumentUrl.orEmpty()
            )
        } else {
            VehicleRegulatoryDocs()
        }

        return DriverApplication(
            applicationId = profile?.driverProfileId?.let { "RM-DRV-$it" } ?: "RM-DRV",
            personalInfo = personal,
            identityDocs = identity,
            licenseInfo = licenseInfo,
            vehicleDetails = vehicleDetails,
            vehicleDocs = vehicleDocs,
            status = statusEnum,
            adminFeedback = verification?.verificationRemarks
        )
    }

    companion object {
        fun formatIsoToDisplayDate(iso: String?): String {
            if (iso.isNullOrBlank()) return ""
            return try {
                LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
            } catch (_: Exception) {
                iso
            }
        }
    }
}

class DriverViewModel(
    private val driverApi: DriverApi = NetworkModule.driverApi
) : ViewModel() {

    private val _uiState = MutableStateFlow(DriverUiState())
    val uiState: StateFlow<DriverUiState> = _uiState.asStateFlow()

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(errorMessage = null, infoMessage = null)
    }

    fun loadDriverData() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val profileRes = safeApiCall { driverApi.getProfile() }
            val verificationRes = safeApiCall { driverApi.getVerificationStatus() }
            val licenseRes = safeApiCall { driverApi.getLicense() }
            val vehicleRes = safeApiCall { driverApi.getVehicle() }
            val ridesRes = safeApiCall { driverApi.getRides(page = 0, size = 30) }
            val bookingsRes = safeApiCall { driverApi.getAllBookings(page = 0, size = 50) }
            val requestsRes = safeApiCall { driverApi.getAvailableRideRequests() }

            _uiState.value = _uiState.value.copy(
                isLoading = false,
                profile = (profileRes as? ApiResult.Success)?.data ?: _uiState.value.profile,
                verification = (verificationRes as? ApiResult.Success)?.data ?: _uiState.value.verification,
                license = (licenseRes as? ApiResult.Success)?.data ?: _uiState.value.license,
                vehicle = (vehicleRes as? ApiResult.Success)?.data ?: _uiState.value.vehicle,
                rides = (ridesRes as? ApiResult.Success)?.data?.content ?: _uiState.value.rides,
                allBookings = (bookingsRes as? ApiResult.Success)?.data?.content ?: _uiState.value.allBookings,
                availableRideRequests = (requestsRes as? ApiResult.Success)?.data ?: _uiState.value.availableRideRequests,
                errorMessage = (profileRes as? ApiResult.Error)?.message
            )
        }
    }

    fun refreshAvailableRequests() {
        viewModelScope.launch {
            when (val res = safeApiCall { driverApi.getAvailableRideRequests() }) {
                is ApiResult.Success -> _uiState.value = _uiState.value.copy(availableRideRequests = res.data)
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(errorMessage = res.message)
            }
        }
    }

    fun acceptRideRequest(
        requestId: Long,
        onSuccess: (DriverBookingSummaryResponse) -> Unit = {}
    ) {
        if (_uiState.value.processingRequestId != null) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(processingRequestId = requestId, errorMessage = null)
            when (val res = safeApiCall { driverApi.acceptRideRequest(requestId) }) {
                is ApiResult.Success -> {
                    val createdBooking = res.data
                    _uiState.value = _uiState.value.copy(
                        processingRequestId = null,
                        availableRideRequests = _uiState.value.availableRideRequests.filterNot { it.rideRequestId == requestId },
                        allBookings = listOf(createdBooking) + _uiState.value.allBookings,
                        infoMessage = "Request accepted! Booking ${createdBooking.bookingReference} added to Bookings."
                    )
                    loadDriverData()
                    onSuccess(createdBooking)
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        processingRequestId = null,
                        errorMessage = res.message
                    )
                    refreshAvailableRequests()
                }
            }
        }
    }

    fun rejectRideRequest(requestId: Long, reason: String? = null) {
        if (_uiState.value.processingRequestId != null) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(processingRequestId = requestId, errorMessage = null)
            when (val res = safeApiCall { driverApi.rejectRideRequest(requestId, RejectRideRequestPayload(reason)) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        processingRequestId = null,
                        availableRideRequests = _uiState.value.availableRideRequests.filterNot { it.rideRequestId == requestId },
                        infoMessage = "Ride request declined."
                    )
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        processingRequestId = null,
                        errorMessage = res.message
                    )
                }
            }
        }
    }

    fun refreshBookings() {
        viewModelScope.launch {
            when (val res = safeApiCall { driverApi.getAllBookings(page = 0, size = 50) }) {
                is ApiResult.Success -> _uiState.value = _uiState.value.copy(allBookings = res.data.content)
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(errorMessage = res.message)
            }
        }
    }

    fun toggleAvailability(available: Boolean) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            when (val res = safeApiCall { driverApi.updateAvailability(DriverAvailabilityRequest(available)) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        profile = res.data,
                        infoMessage = if (res.data.available) "You are now ONLINE for airport rides." else "You are now OFFLINE."
                    )
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun saveProfileAndIdentity(
        personal: DriverPersonalInfo,
        identity: DriverIdentityDocs?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val req = UpdateDriverProfileRequest(
                fullName = personal.fullName.trim().takeIf { it.isNotBlank() },
                phoneNumber = personal.mobileNumber.trim().takeIf { it.isNotBlank() },
                dateOfBirth = toIsoDateOrNull(personal.dateOfBirth),
                residentialAddress = personal.residentialAddress.trim().takeIf { it.isNotBlank() },
                emergencyContactName = personal.emergencyContactName.trim().takeIf { it.isNotBlank() },
                emergencyContactPhone = personal.emergencyContactNumber.trim().takeIf { it.isNotBlank() },
                panNumber = identity?.panNumberMasked?.trim()?.uppercase()
                    ?.takeIf { it.matches(Regex("^[A-Z]{5}[0-9]{4}[A-Z]$")) }
            )
            when (val res = safeApiCall { driverApi.updateProfile(req) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, profile = res.data)
                    onSuccess()
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun saveLicense(info: DriverLicenseInfo, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val req = DriverLicenseRequest(
                licenseNumber = info.licenseNumber.trim().uppercase(),
                licenseCategory = info.licenseCategory.trim().ifBlank { "LMV-TR" },
                licenseIssueDate = toIsoDateOrNull(info.issueDate),
                licenseExpiryDate = toIsoDateOrNull(info.expiryDate) ?: LocalDate.now().plusYears(3).toString(),
                licenseFrontDocumentUrl = info.licenseFrontUri?.takeIf { it.isNotBlank() },
                licenseBackDocumentUrl = info.licenseBackUri?.takeIf { it.isNotBlank() }
            )
            when (val res = safeApiCall { driverApi.saveLicense(req) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, license = res.data)
                    loadDriverData()
                    onSuccess()
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun saveVehicleAndDocuments(
        details: VehicleDetails,
        docs: VehicleRegulatoryDocs,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val category = when (details.vehicleCategory.uppercase()) {
                "SUV" -> "SUV"
                "EV" -> "EV"
                "COMPACT", "HATCHBACK" -> "COMPACT"
                else -> "SEDAN"
            }
            val req = VehicleRequest(
                registrationNumber = details.registrationNumber.trim().uppercase(),
                manufacturer = details.manufacturer.trim(),
                model = details.model.trim(),
                manufacturingYear = details.manufacturingYear.toIntOrNull() ?: 2022,
                vehicleCategory = category,
                passengerCapacityExclDriver = details.passengerCapacityExclDriver.coerceIn(3, 8),
                luggageCapacityBags = details.luggageCapacityBags.coerceIn(1, 6),
                vehicleFrontImageUrl = details.vehicleFrontUri?.takeIf { it.isNotBlank() },
                vehicleRearImageUrl = details.vehicleRearUri?.takeIf { it.isNotBlank() },
                rcNumber = docs.rcNumber.trim().uppercase(),
                rcDocumentUrl = docs.rcDocUri?.takeIf { it.isNotBlank() },
                insurancePolicyNumber = docs.insurancePolicyNumber.trim(),
                insuranceExpiryDate = toIsoDateOrNull(docs.insuranceExpiryDate) ?: LocalDate.now().plusYears(1).toString(),
                insuranceDocumentUrl = docs.insuranceDocUri?.takeIf { it.isNotBlank() },
                pucExpiryDate = toIsoDateOrNull(docs.pucExpiryDate) ?: LocalDate.now().plusMonths(6).toString(),
                pucDocumentUrl = docs.pucDocUri?.takeIf { it.isNotBlank() },
                fitnessExpiryDate = toIsoDateOrNull(docs.fitnessExpiryDate),
                fitnessDocumentUrl = docs.fitnessDocUri?.takeIf { it.isNotBlank() },
                commercialPermitExpiryDate = toIsoDateOrNull(docs.commercialPermitExpiryDate),
                commercialPermitDocumentUrl = docs.commercialPermitDocumentUrlOrNull()
            )
            val alreadyRegistered = _uiState.value.vehicle != null
            val res = if (alreadyRegistered) {
                safeApiCall { driverApi.updateVehicle(req) }
            } else {
                safeApiCall { driverApi.registerVehicle(req) }
            }
            when (res) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, vehicle = res.data)
                    loadDriverData()
                    onSuccess()
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun publishRide(
        airportCode: String,
        airportName: String,
        terminal: String,
        pillar: String?,
        destinationName: String,
        destinationLocality: String,
        departureMinutesFromNow: Long,
        offeredSeats: Int,
        luggageBags: Int,
        farePerPassenger: Double,
        notes: String?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isPublishingRide = true, errorMessage = null)
            val departureTime = Instant.now().plus(departureMinutesFromNow.coerceAtLeast(20), ChronoUnit.MINUTES).toString()
            val req = CreateRideRequest(
                sourceAirportCode = airportCode.trim().uppercase(),
                sourceAirportName = airportName,
                pickupTerminal = terminal.trim(),
                pickupPillar = pillar?.trim()?.takeIf { it.isNotBlank() },
                destinationName = destinationName.trim(),
                destinationLocality = destinationLocality.trim(),
                departureTime = departureTime,
                totalOfferedSeats = offeredSeats,
                availableLuggageBags = luggageBags,
                farePerPassenger = farePerPassenger,
                rideNotes = notes?.trim()?.takeIf { it.isNotBlank() }
            )
            when (val res = safeApiCall { driverApi.createRide(req) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isPublishingRide = false,
                        rides = listOf(res.data) + _uiState.value.rides,
                        infoMessage = "Ride #${res.data.rideId} published (${res.data.sourceAirportCode} → ${res.data.destinationName})."
                    )
                    onSuccess()
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(isPublishingRide = false, errorMessage = res.message)
                }
            }
        }
    }

    fun loadRideBookings(rideId: Long) {
        viewModelScope.launch {
            when (val res = safeApiCall { driverApi.getRideBookings(rideId, page = 0, size = 20) }) {
                is ApiResult.Success -> {
                    val updated = _uiState.value.selectedRideBookings.toMutableMap()
                    updated[rideId] = res.data.content
                    _uiState.value = _uiState.value.copy(selectedRideBookings = updated)
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(errorMessage = res.message)
                }
            }
        }
    }

    fun updateRideStatus(rideId: Long, targetStatus: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            when (val res = safeApiCall { driverApi.updateRideStatus(rideId, UpdateRideStatusRequest(targetStatus)) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        rides = _uiState.value.rides.map { if (it.rideId == rideId) res.data else it },
                        infoMessage = "Ride #$rideId updated to ${res.data.status}."
                    )
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun updateRideSeats(rideId: Long, newTotalSeats: Int) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            when (val res = safeApiCall { driverApi.updateRideSeats(rideId, UpdateRideSeatsRequest(newTotalSeats)) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        rides = _uiState.value.rides.map { if (it.rideId == rideId) res.data else it },
                        infoMessage = "Ride #$rideId seats updated."
                    )
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun cancelRide(rideId: Long, reason: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val safeReason = if (reason.trim().length >= 10) reason.trim() else "Driver cancelled scheduled airport ride."
            when (val res = safeApiCall { driverApi.cancelRide(rideId, CancelRideRequest(safeReason)) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        rides = _uiState.value.rides.map { if (it.rideId == rideId) res.data else it },
                        infoMessage = "Ride #$rideId cancelled. Associated bookings and refunds were processed."
                    )
                }
                is ApiResult.Error -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    private fun VehicleRegulatoryDocs.commercialPermitDocumentUrlOrNull(): String? =
        commercialPermitUri?.takeIf { it.isNotBlank() }

    private fun toIsoDateOrNull(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) return trimmed
        return try {
            LocalDate.parse(trimmed, DateTimeFormatter.ofPattern("dd/MM/yyyy")).toString()
        } catch (_: Exception) {
            null
        }
    }
}
