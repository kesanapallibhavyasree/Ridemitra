package com.ridemitra.app.data.remote.api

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
import com.ridemitra.app.data.remote.dto.PagedResponse
import com.ridemitra.app.data.remote.dto.RejectRideRequestPayload
import com.ridemitra.app.data.remote.dto.UpdateDriverProfileRequest
import com.ridemitra.app.data.remote.dto.UpdateRideSeatsRequest
import com.ridemitra.app.data.remote.dto.UpdateRideStatusRequest
import com.ridemitra.app.data.remote.dto.VehicleRequest
import com.ridemitra.app.data.remote.dto.VehicleResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface DriverApi {

    @GET("api/driver/profile")
    suspend fun getProfile(): DriverProfileResponse

    @PUT("api/driver/profile")
    suspend fun updateProfile(@Body request: UpdateDriverProfileRequest): DriverProfileResponse

    @PATCH("api/driver/availability")
    suspend fun updateAvailability(@Body request: DriverAvailabilityRequest): DriverProfileResponse

    @GET("api/driver/license")
    suspend fun getLicense(): DriverLicenseResponse

    @POST("api/driver/license")
    suspend fun saveLicense(@Body request: DriverLicenseRequest): DriverLicenseResponse

    @PUT("api/driver/license")
    suspend fun updateLicense(@Body request: DriverLicenseRequest): DriverLicenseResponse

    @GET("api/driver/vehicle")
    suspend fun getVehicle(): VehicleResponse

    @POST("api/driver/vehicle")
    suspend fun registerVehicle(@Body request: VehicleRequest): VehicleResponse

    @PUT("api/driver/vehicle")
    suspend fun updateVehicle(@Body request: VehicleRequest): VehicleResponse

    @GET("api/driver/verification")
    suspend fun getVerificationStatus(): DriverVerificationStatusResponse

    @POST("api/driver/rides")
    suspend fun createRide(@Body request: CreateRideRequest): DriverRideResponse

    @GET("api/driver/rides")
    suspend fun getRides(
        @Query("status") status: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): PagedResponse<DriverRideResponse>

    @GET("api/driver/rides/{rideId}")
    suspend fun getRide(@Path("rideId") rideId: Long): DriverRideResponse

    @PATCH("api/driver/rides/{rideId}/seats")
    suspend fun updateRideSeats(
        @Path("rideId") rideId: Long,
        @Body request: UpdateRideSeatsRequest
    ): DriverRideResponse

    @PATCH("api/driver/rides/{rideId}/status")
    suspend fun updateRideStatus(
        @Path("rideId") rideId: Long,
        @Body request: UpdateRideStatusRequest
    ): DriverRideResponse

    @POST("api/driver/rides/{rideId}/cancel")
    suspend fun cancelRide(
        @Path("rideId") rideId: Long,
        @Body request: CancelRideRequest
    ): DriverRideResponse

    @GET("api/driver/bookings")
    suspend fun getAllBookings(
        @Query("status") status: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 50
    ): PagedResponse<DriverBookingSummaryResponse>

    @GET("api/driver/rides/{rideId}/bookings")
    suspend fun getRideBookings(
        @Path("rideId") rideId: Long,
        @Query("status") status: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): PagedResponse<DriverBookingSummaryResponse>

    @GET("api/driver/ride-requests")
    suspend fun getAvailableRideRequests(): List<DriverAvailableRequestResponse>

    @POST("api/driver/ride-requests/{requestId}/accept")
    suspend fun acceptRideRequest(@Path("requestId") requestId: Long): DriverBookingSummaryResponse

    @POST("api/driver/ride-requests/{requestId}/reject")
    suspend fun rejectRideRequest(
        @Path("requestId") requestId: Long,
        @Body payload: RejectRideRequestPayload? = null
    ): Map<String, String>
}
