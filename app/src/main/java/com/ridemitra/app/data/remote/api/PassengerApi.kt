package com.ridemitra.app.data.remote.api

import com.ridemitra.app.data.remote.dto.BookingCancellationResponse
import com.ridemitra.app.data.remote.dto.BookingResponse
import com.ridemitra.app.data.remote.dto.CancelBookingRequest
import com.ridemitra.app.data.remote.dto.CreateBookingRequest
import com.ridemitra.app.data.remote.dto.CreateRideRequestPayload
import com.ridemitra.app.data.remote.dto.InitiatePaymentRequest
import com.ridemitra.app.data.remote.dto.InitiateRideRequestPaymentPayload
import com.ridemitra.app.data.remote.dto.PagedResponse
import com.ridemitra.app.data.remote.dto.PassengerProfileResponse
import com.ridemitra.app.data.remote.dto.PassengerRideSearchResponse
import com.ridemitra.app.data.remote.dto.PaymentResponse
import com.ridemitra.app.data.remote.dto.RefundResponse
import com.ridemitra.app.data.remote.dto.RideMatchRequest
import com.ridemitra.app.data.remote.dto.RideMatchResponse
import com.ridemitra.app.data.remote.dto.RideRequestCancellationResponse
import com.ridemitra.app.data.remote.dto.RideRequestResponse
import com.ridemitra.app.data.remote.dto.UpdatePassengerProfileRequest
import com.ridemitra.app.data.remote.dto.VerifyPaymentRequest
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface PassengerApi {

    @GET("api/passenger/profile")
    suspend fun getProfile(): PassengerProfileResponse

    @PUT("api/passenger/profile")
    suspend fun updateProfile(@Body request: UpdatePassengerProfileRequest): PassengerProfileResponse

    @GET("api/passenger/rides/search")
    suspend fun searchRides(
        @Query("airportCode") airportCode: String? = null,
        @Query("destination") destination: String? = null,
        @Query("departureFrom") departureFrom: String? = null,
        @Query("departureTo") departureTo: String? = null,
        @Query("vehicleCategory") vehicleCategory: String? = null,
        @Query("minSeats") minSeats: Int? = null,
        @Query("maxFare") maxFare: Double? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): PagedResponse<PassengerRideSearchResponse>

    @GET("api/passenger/rides/{rideId}")
    suspend fun getRideDetails(@Path("rideId") rideId: Long): PassengerRideSearchResponse

    @POST("api/passenger/matches")
    suspend fun findMatches(@Body request: RideMatchRequest): RideMatchResponse

    @GET("api/passenger/matches/quick")
    suspend fun quickMatch(
        @Query("airportCode") airportCode: String,
        @Query("destination") destination: String,
        @Query("preferredDepartureTime") preferredDepartureTime: String,
        @Query("locality") locality: String? = null,
        @Query("requestedSeats") requestedSeats: Int = 1,
        @Query("requiredLuggageBags") requiredLuggageBags: Int = 1,
        @Query("rideOptionType") rideOptionType: String = "SHARED_POOL",
        @Query("preferredVehicleCategory") preferredVehicleCategory: String? = null,
        @Query("maxFare") maxFare: Double? = null,
        @Query("includeAlternatives") includeAlternatives: Boolean = true
    ): RideMatchResponse

    @POST("api/passenger/bookings")
    suspend fun createBooking(@Body request: CreateBookingRequest): BookingResponse

    @GET("api/passenger/bookings")
    suspend fun getBookings(
        @Query("status") status: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): PagedResponse<BookingResponse>

    @GET("api/passenger/bookings/{bookingId}")
    suspend fun getBooking(@Path("bookingId") bookingId: Long): BookingResponse

    @POST("api/passenger/bookings/{bookingId}/cancel")
    suspend fun cancelBooking(
        @Path("bookingId") bookingId: Long,
        @Body request: CancelBookingRequest
    ): BookingCancellationResponse

    @GET("api/passenger/bookings/{bookingId}/payment")
    suspend fun getBookingPayments(@Path("bookingId") bookingId: Long): List<PaymentResponse>

    @GET("api/passenger/bookings/{bookingId}/refund")
    suspend fun getBookingRefund(@Path("bookingId") bookingId: Long): RefundResponse

    @POST("api/passenger/payments/initiate")
    suspend fun initiatePayment(@Body request: InitiatePaymentRequest): PaymentResponse

    @POST("api/passenger/payments/verify")
    suspend fun verifyPayment(@Body request: VerifyPaymentRequest): PaymentResponse

    // Path 2: On-demand Ride Request & Allocation APIs
    @POST("api/passenger/ride-requests")
    suspend fun createRideRequest(@Body request: CreateRideRequestPayload): RideRequestResponse

    @GET("api/passenger/ride-requests")
    suspend fun getRideRequests(
        @Query("status") status: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 30
    ): PagedResponse<RideRequestResponse>

    @GET("api/passenger/ride-requests/{requestId}")
    suspend fun getRideRequest(@Path("requestId") requestId: Long): RideRequestResponse

    @POST("api/passenger/ride-requests/{requestId}/payments/initiate")
    suspend fun initiateRideRequestAdvancePayment(
        @Path("requestId") requestId: Long,
        @Body request: InitiateRideRequestPaymentPayload
    ): PaymentResponse

    @POST("api/passenger/ride-requests/{requestId}/cancel")
    suspend fun cancelRideRequest(
        @Path("requestId") requestId: Long,
        @Body request: CancelBookingRequest
    ): RideRequestCancellationResponse

    @GET("api/passenger/ride-requests/{requestId}/refund")
    suspend fun getRideRequestRefund(@Path("requestId") requestId: Long): RefundResponse
}
