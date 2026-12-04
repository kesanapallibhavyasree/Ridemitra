package com.ridemitra.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ridemitra.app.data.remote.ApiResult
import com.ridemitra.app.data.remote.NetworkModule
import com.ridemitra.app.data.remote.api.AdminApi
import com.ridemitra.app.data.remote.dto.AdminActivityLogResponse
import com.ridemitra.app.data.remote.dto.AdminApprovalRequest
import com.ridemitra.app.data.remote.dto.AdminDashboardStatsResponse
import com.ridemitra.app.data.remote.dto.AdminDriverSummaryResponse
import com.ridemitra.app.data.remote.dto.AdminPassengerResponse
import com.ridemitra.app.data.remote.dto.AdminReasonRequest
import com.ridemitra.app.data.remote.dto.AdminUserResponse
import com.ridemitra.app.data.remote.dto.BookingResponse
import com.ridemitra.app.data.remote.dto.CancelBookingRequest
import com.ridemitra.app.data.remote.dto.PaymentResponse
import com.ridemitra.app.data.remote.dto.RefundResponse
import com.ridemitra.app.data.remote.safeApiCall
import com.ridemitra.app.domain.model.AdminBookingSummary
import com.ridemitra.app.domain.model.AdminDashboardStats
import com.ridemitra.app.domain.model.AdminDriverApplicationSummary
import com.ridemitra.app.domain.model.AdminDriverStatus
import com.ridemitra.app.domain.model.AdminNotification
import com.ridemitra.app.domain.model.AdminNotificationType
import com.ridemitra.app.domain.model.AdminPassengerSummary
import com.ridemitra.app.domain.model.AdminPaymentRecord
import com.ridemitra.app.domain.model.AdminRideStatus
import com.ridemitra.app.domain.model.AdminRole
import com.ridemitra.app.domain.model.AdminUser
import com.ridemitra.app.domain.model.PassengerAccountStatus
import com.ridemitra.app.domain.model.PaymentStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AdminUiState(
    val isLoading: Boolean = false,
    val me: AdminUserResponse? = null,
    val stats: AdminDashboardStatsResponse? = null,
    val drivers: List<AdminDriverSummaryResponse> = emptyList(),
    val passengers: List<AdminPassengerResponse> = emptyList(),
    val bookings: List<BookingResponse> = emptyList(),
    val payments: List<PaymentResponse> = emptyList(),
    val refunds: List<RefundResponse> = emptyList(),
    val activities: List<AdminActivityLogResponse> = emptyList(),
    val errorMessage: String? = null,
    val infoMessage: String? = null
) {
    fun toDomainAdminUser(): AdminUser {
        return if (me != null) {
            AdminUser(
                adminId = "ADMIN-${me.userId}",
                name = me.fullName,
                email = me.email,
                role = AdminRole.SUPER_ADMIN,
                lastLogin = me.updatedAt ?: "Active Session"
            )
        } else {
            AdminUser()
        }
    }

    fun toDomainStats(): AdminDashboardStats {
        val s = stats ?: return AdminDashboardStats(isDemoData = false, totalPassengers = 0, totalDrivers = 0, pendingApplications = 0, approvedDrivers = 0, activeRides = 0, completedRidesToday = 0, cancelledRidesToday = 0, platformRevenueToday = 0.0, platformRevenueMonth = 0.0, newPassengersToday = 0, newDriverApplicationsToday = 0)
        return AdminDashboardStats(
            isDemoData = false,
            totalPassengers = s.totalPassengers.toInt(),
            totalDrivers = s.totalDrivers.toInt(),
            pendingApplications = (s.pendingVerificationDrivers + s.uploadedVerificationDrivers).toInt(),
            approvedDrivers = s.approvedDrivers.toInt(),
            activeRides = bookings.count { it.status == "CONFIRMED" || it.status == "PENDING_PAYMENT" },
            completedRidesToday = s.totalCompletedDriverRides.toInt(),
            cancelledRidesToday = bookings.count { it.status == "CANCELLED" },
            platformRevenueToday = payments.filter { it.status == "CAPTURED" }.sumOf { it.amount },
            platformRevenueMonth = payments.filter { it.status == "CAPTURED" }.sumOf { it.amount },
            newPassengersToday = 0,
            newDriverApplicationsToday = s.uploadedVerificationDrivers.toInt()
        )
    }

    fun toDomainDriverSummaries(): List<AdminDriverApplicationSummary> {
        return drivers.map { d ->
            val mappedStatus = when (d.verificationStatus.uppercase()) {
                "NOT_SUBMITTED", "UPLOADED" -> AdminDriverStatus.PENDING_VERIFICATION
                "PENDING_REVIEW" -> AdminDriverStatus.UNDER_REVIEW
                "APPROVED" -> AdminDriverStatus.APPROVED
                "REJECTED" -> AdminDriverStatus.REJECTED
                "SUSPENDED" -> AdminDriverStatus.SUSPENDED
                "EXPIRED" -> AdminDriverStatus.EXPIRED
                else -> AdminDriverStatus.PENDING_VERIFICATION
            }
            AdminDriverApplicationSummary(
                applicationId = d.driverProfileId.toString(),
                driverName = d.fullName,
                driverId = d.userId.toString(),
                mobileNumberMasked = d.phoneNumber,
                vehicleRegNumber = d.vehicleRegistrationNumber ?: "Not Registered",
                registrationDate = d.createdAt?.take(10) ?: "",
                status = mappedStatus,
                city = "Airport Fleet",
                isDemoData = false
            )
        }
    }

    fun toDomainPassengers(): List<AdminPassengerSummary> {
        return passengers.map { p ->
            val status = when (p.accountStatus.uppercase()) {
                "ACTIVE" -> PassengerAccountStatus.ACTIVE
                "BLOCKED", "INACTIVE" -> PassengerAccountStatus.SUSPENDED
                else -> PassengerAccountStatus.UNDER_REVIEW
            }
            AdminPassengerSummary(
                userId = p.userId.toString(),
                name = p.fullName,
                mobileNumberMasked = p.phoneNumber,
                email = p.email,
                registrationDate = p.createdAt?.take(10) ?: "",
                totalBookings = p.completedRidesCount,
                completedRides = p.completedRidesCount,
                cancelledRides = 0,
                accountStatus = status,
                isDemoData = false
            )
        }
    }

    fun toDomainBookings(): List<AdminBookingSummary> {
        return bookings.map { b ->
            val status = when (b.status.uppercase()) {
                "PENDING_PAYMENT" -> AdminRideStatus.REQUESTED
                "CONFIRMED" -> AdminRideStatus.CONFIRMED
                "COMPLETED" -> AdminRideStatus.COMPLETED
                "CANCELLED", "EXPIRED" -> AdminRideStatus.CANCELLED
                else -> AdminRideStatus.REQUESTED
            }
            AdminBookingSummary(
                bookingId = b.bookingReference,
                passengerName = b.passengerName,
                driverName = b.driverName,
                pickupAirport = "${b.sourceAirportCode} (${b.pickupTerminal})",
                destination = "${b.destinationName}, ${b.destinationLocality}",
                rideType = b.rideOptionType,
                passengerCount = b.requestedSeats,
                bookingTime = b.createdAt?.take(16) ?: "",
                scheduledDeparture = b.departureTime.take(16),
                fare = b.finalAmount,
                status = status,
                isDemoData = false
            )
        }
    }

    fun toDomainPayments(): List<AdminPaymentRecord> {
        val refundByBooking = refunds.associateBy { it.bookingId }
        return payments.map { p ->
            val rf = refundByBooking[p.bookingId]
            val payStatus = when (p.status.uppercase()) {
                "CAPTURED" -> PaymentStatus.PAID
                "REFUNDED" -> PaymentStatus.REFUNDED
                "PARTIALLY_REFUNDED" -> PaymentStatus.PARTIAL_REFUND
                "FAILED" -> PaymentStatus.FAILED
                else -> PaymentStatus.PENDING
            }
            AdminPaymentRecord(
                transactionId = p.transactionReference,
                bookingId = p.bookingReference,
                passengerName = "Booking #${p.bookingId}",
                driverName = p.gatewayProvider,
                totalFare = p.amount,
                advancePayment = p.amount,
                remainingPayment = 0.0,
                platformCommission = 0.0,
                driverPayout = p.amount,
                paymentStatus = payStatus,
                refundStatus = rf?.status ?: "N/A",
                refundAmount = rf?.refundAmount ?: 0.0,
                paymentDate = p.paidAt?.take(16) ?: p.createdAt?.take(16) ?: "",
                isDemoData = false
            )
        }
    }

    fun toDomainActivityNotifications(): List<AdminNotification> {
        return activities.map { act ->
            AdminNotification(
                notificationId = "ACT-${act.id}",
                title = "${act.action} (${act.targetType})",
                message = "${act.adminEmail}: ${act.previousState ?: "-"} → ${act.newState ?: "-"}${act.remarks?.let { " ($it)" } ?: ""}",
                type = if (act.action.contains("REFUND") || act.action.contains("BOOKING")) {
                    AdminNotificationType.PAYMENT_ISSUE
                } else {
                    AdminNotificationType.DOCUMENT_REVIEW_NEEDED
                },
                timestamp = act.createdAt?.take(16) ?: "",
                isRead = true
            )
        }
    }
}

class AdminViewModel(
    private val adminApi: AdminApi = NetworkModule.adminApi
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(errorMessage = null, infoMessage = null)
    }

    fun loadAllAdminData() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val meRes = safeApiCall { adminApi.getMe() }
            val statsRes = safeApiCall { adminApi.getDashboardStats() }
            val driversRes = safeApiCall { adminApi.getDriverVerifications(page = 0, size = 50) }
            val passengersRes = safeApiCall { adminApi.getPassengers(page = 0, size = 50) }
            val bookingsRes = safeApiCall { adminApi.getBookings(page = 0, size = 50) }
            val paymentsRes = safeApiCall { adminApi.getPayments(page = 0, size = 50) }
            val refundsRes = safeApiCall { adminApi.getRefunds(page = 0, size = 50) }
            val activitiesRes = safeApiCall { adminApi.getActivities(page = 0, size = 30) }

            _uiState.value = _uiState.value.copy(
                isLoading = false,
                me = (meRes as? ApiResult.Success)?.data ?: _uiState.value.me,
                stats = (statsRes as? ApiResult.Success)?.data ?: _uiState.value.stats,
                drivers = (driversRes as? ApiResult.Success)?.data?.content ?: _uiState.value.drivers,
                passengers = (passengersRes as? ApiResult.Success)?.data?.content ?: _uiState.value.passengers,
                bookings = (bookingsRes as? ApiResult.Success)?.data?.content ?: _uiState.value.bookings,
                payments = (paymentsRes as? ApiResult.Success)?.data?.content ?: _uiState.value.payments,
                refunds = (refundsRes as? ApiResult.Success)?.data?.content ?: _uiState.value.refunds,
                activities = (activitiesRes as? ApiResult.Success)?.data?.content ?: _uiState.value.activities,
                errorMessage = (statsRes as? ApiResult.Error)?.message
            )
        }
    }

    fun approveDriver(driverProfileId: Long, remarks: String? = "Approved by admin.") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            when (val res = safeApiCall { adminApi.approveDriver(driverProfileId, AdminApprovalRequest(remarks)) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        infoMessage = "Driver profile #$driverProfileId approved."
                    )
                    loadAllAdminData()
                }
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
            }
        }
    }

    fun rejectDriver(driverProfileId: Long, reason: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val validReason = if (reason.trim().length >= 10) reason.trim() else "Rejected due to incomplete or invalid documents."
            when (val res = safeApiCall { adminApi.rejectDriver(driverProfileId, AdminReasonRequest(validReason)) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        infoMessage = "Driver profile #$driverProfileId rejected."
                    )
                    loadAllAdminData()
                }
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
            }
        }
    }

    fun suspendDriver(driverProfileId: Long, reason: String = "Suspended by compliance review.") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val validReason = if (reason.trim().length >= 10) reason.trim() else "Suspended by compliance review."
            when (val res = safeApiCall { adminApi.suspendDriver(driverProfileId, AdminReasonRequest(validReason)) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        infoMessage = "Driver profile #$driverProfileId suspended."
                    )
                    loadAllAdminData()
                }
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
            }
        }
    }

    fun activateUser(userId: Long) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            when (val res = safeApiCall { adminApi.activateUser(userId, AdminApprovalRequest("Activated by admin.")) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, infoMessage = "User #$userId activated.")
                    loadAllAdminData()
                }
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
            }
        }
    }

    fun blockUser(userId: Long, reason: String = "Account blocked by platform administrator.") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val validReason = if (reason.trim().length >= 10) reason.trim() else "Account blocked by platform administrator."
            when (val res = safeApiCall { adminApi.blockUser(userId, AdminReasonRequest(validReason)) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, infoMessage = "User #$userId blocked.")
                    loadAllAdminData()
                }
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
            }
        }
    }

    fun cancelBooking(bookingId: Long, reason: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val validReason = if (reason.trim().length >= 10) reason.trim() else "Booking cancelled by platform administrator."
            when (val res = safeApiCall { adminApi.cancelBooking(bookingId, CancelBookingRequest(validReason)) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, infoMessage = res.data.message)
                    loadAllAdminData()
                }
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
            }
        }
    }

    fun retryRefund(refundId: Long) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            when (val res = safeApiCall { adminApi.retryRefund(refundId) }) {
                is ApiResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        infoMessage = "Refund #${res.data.refundReference}: ${res.data.status}"
                    )
                    loadAllAdminData()
                }
                is ApiResult.Error -> _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = res.message)
            }
        }
    }
}
