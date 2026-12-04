package com.ridemitra.app.data.remote.api

import com.ridemitra.app.data.remote.dto.AdminActivityLogResponse
import com.ridemitra.app.data.remote.dto.AdminApprovalRequest
import com.ridemitra.app.data.remote.dto.AdminDashboardStatsResponse
import com.ridemitra.app.data.remote.dto.AdminDriverDetailResponse
import com.ridemitra.app.data.remote.dto.AdminDriverSummaryResponse
import com.ridemitra.app.data.remote.dto.AdminPassengerResponse
import com.ridemitra.app.data.remote.dto.AdminReasonRequest
import com.ridemitra.app.data.remote.dto.AdminUserResponse
import com.ridemitra.app.data.remote.dto.BookingCancellationResponse
import com.ridemitra.app.data.remote.dto.BookingResponse
import com.ridemitra.app.data.remote.dto.CancelBookingRequest
import com.ridemitra.app.data.remote.dto.PagedResponse
import com.ridemitra.app.data.remote.dto.PassengerIdentityVerificationRequest
import com.ridemitra.app.data.remote.dto.PaymentResponse
import com.ridemitra.app.data.remote.dto.RefundResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface AdminApi {

    @GET("api/admin/me")
    suspend fun getMe(): AdminUserResponse

    @GET("api/admin/dashboard/stats")
    suspend fun getDashboardStats(): AdminDashboardStatsResponse

    @GET("api/admin/drivers")
    suspend fun getDrivers(
        @Query("verificationStatus") verificationStatus: String? = null,
        @Query("accountStatus") accountStatus: String? = null,
        @Query("search") search: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): PagedResponse<AdminDriverSummaryResponse>

    @GET("api/admin/drivers/{userId}")
    suspend fun getDriverDetail(@Path("userId") userId: Long): AdminDriverDetailResponse

    @GET("api/admin/driver-verifications")
    suspend fun getDriverVerifications(
        @Query("verificationStatus") verificationStatus: String? = null,
        @Query("search") search: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): PagedResponse<AdminDriverSummaryResponse>

    @POST("api/admin/driver-verifications/{driverProfileId}/approve")
    suspend fun approveDriver(
        @Path("driverProfileId") driverProfileId: Long,
        @Body request: AdminApprovalRequest? = null
    ): AdminDriverDetailResponse

    @POST("api/admin/driver-verifications/{driverProfileId}/reject")
    suspend fun rejectDriver(
        @Path("driverProfileId") driverProfileId: Long,
        @Body request: AdminReasonRequest
    ): AdminDriverDetailResponse

    @POST("api/admin/driver-verifications/{driverProfileId}/suspend")
    suspend fun suspendDriver(
        @Path("driverProfileId") driverProfileId: Long,
        @Body request: AdminReasonRequest
    ): AdminDriverDetailResponse

    @GET("api/admin/users")
    suspend fun getUsers(
        @Query("role") role: String? = null,
        @Query("status") status: String? = null,
        @Query("search") search: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): PagedResponse<AdminUserResponse>

    @PATCH("api/admin/users/{userId}/activate")
    suspend fun activateUser(
        @Path("userId") userId: Long,
        @Body request: AdminApprovalRequest? = null
    ): AdminUserResponse

    @PATCH("api/admin/users/{userId}/deactivate")
    suspend fun deactivateUser(
        @Path("userId") userId: Long,
        @Body request: AdminApprovalRequest? = null
    ): AdminUserResponse

    @PATCH("api/admin/users/{userId}/block")
    suspend fun blockUser(
        @Path("userId") userId: Long,
        @Body request: AdminReasonRequest
    ): AdminUserResponse

    @GET("api/admin/passengers")
    suspend fun getPassengers(
        @Query("status") status: String? = null,
        @Query("identityVerified") identityVerified: Boolean? = null,
        @Query("search") search: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): PagedResponse<AdminPassengerResponse>

    @PATCH("api/admin/passengers/{userId}/identity-verification")
    suspend fun updatePassengerIdentity(
        @Path("userId") userId: Long,
        @Body request: PassengerIdentityVerificationRequest
    ): AdminPassengerResponse

    @GET("api/admin/bookings")
    suspend fun getBookings(
        @Query("status") status: String? = null,
        @Query("rideId") rideId: Long? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): PagedResponse<BookingResponse>

    @POST("api/admin/bookings/{bookingId}/cancel")
    suspend fun cancelBooking(
        @Path("bookingId") bookingId: Long,
        @Body request: CancelBookingRequest
    ): BookingCancellationResponse

    @GET("api/admin/payments")
    suspend fun getPayments(
        @Query("status") status: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): PagedResponse<PaymentResponse>

    @GET("api/admin/refunds")
    suspend fun getRefunds(
        @Query("status") status: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): PagedResponse<RefundResponse>

    @POST("api/admin/refunds/{refundId}/retry")
    suspend fun retryRefund(@Path("refundId") refundId: Long): RefundResponse

    @GET("api/admin/activities")
    suspend fun getActivities(
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 30
    ): PagedResponse<AdminActivityLogResponse>
}
