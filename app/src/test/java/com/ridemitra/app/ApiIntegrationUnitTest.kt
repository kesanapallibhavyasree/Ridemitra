package com.ridemitra.app

import com.google.gson.Gson
import com.ridemitra.app.data.remote.ApiErrorParser
import com.ridemitra.app.data.remote.ApiResult
import com.ridemitra.app.data.remote.SandboxPaymentHelper
import com.ridemitra.app.data.remote.api.AdminApi
import com.ridemitra.app.data.remote.api.AuthApi
import com.ridemitra.app.data.remote.api.DriverApi
import com.ridemitra.app.data.remote.api.PassengerApi
import com.ridemitra.app.data.remote.dto.BookingResponse
import com.ridemitra.app.data.remote.dto.CreateBookingRequest
import com.ridemitra.app.data.remote.dto.CreateRideRequest
import com.ridemitra.app.data.remote.dto.InitiatePaymentRequest
import com.ridemitra.app.data.remote.dto.LoginRequest
import com.ridemitra.app.data.remote.dto.PassengerRideSearchResponse
import com.ridemitra.app.data.remote.dto.RideMatchItemResponse
import com.ridemitra.app.data.remote.dto.VerifyPaymentRequest
import com.ridemitra.app.data.remote.safeApiCall
import com.ridemitra.app.domain.model.BookingStatus
import com.ridemitra.app.domain.model.FareEstimate
import com.ridemitra.app.domain.model.RideOptionType
import com.ridemitra.app.domain.pricing.AirportPricingEngine
import com.ridemitra.app.ui.viewmodel.PassengerViewModel
import com.ridemitra.app.ui.viewmodel.toDomainRideBooking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException

class ApiIntegrationUnitTest {

    private lateinit var server: MockWebServer
    private lateinit var retrofit: Retrofit

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(GsonConverterFactory.create(Gson()))
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun authLoginParsesJwtAndRoleSummary() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "accessToken": "eyJ.access.token",
                  "refreshToken": "eyJ.refresh.token",
                  "tokenType": "Bearer",
                  "expiresInMs": 900000,
                  "user": {
                    "id": 10,
                    "fullName": "Sneha Rao",
                    "email": "sneha@test.com",
                    "phoneNumber": "+919876543210",
                    "role": "PASSENGER",
                    "status": "ACTIVE"
                  }
                }
                """.trimIndent()
            )
        )
        val authApi = retrofit.create(AuthApi::class.java)
        val res = safeApiCall { authApi.login(LoginRequest("sneha@test.com", "Pass@1234")) }
        assertTrue(res is ApiResult.Success)
        val data = (res as ApiResult.Success).data
        assertEquals("PASSENGER", data.user.role)
        assertEquals("Bearer", data.tokenType)
        assertEquals("/api/auth/login", server.takeRequest().path)
    }

    @Test
    fun passengerBookingPaymentAndSandboxSignatureRoundTrip() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """
                {
                  "bookingId": 700,
                  "bookingReference": "BK-RM-1001",
                  "rideId": 500,
                  "passengerProfileId": 10,
                  "passengerName": "Sneha",
                  "rideOptionType": "SOLO_RIDE",
                  "requestedSeats": 1,
                  "seatsBooked": 3,
                  "luggageBagsBooked": 1,
                  "unitFare": 500.00,
                  "originalAmount": 1500.00,
                  "discountCode": "SOLO10",
                  "discountPercent": 10.00,
                  "discountAmount": 150.00,
                  "finalAmount": 1350.00,
                  "advanceAmount": 135.00,
                  "remainingAmount": 1215.00,
                  "paidAmount": 0.00,
                  "status": "PENDING_PAYMENT",
                  "paymentExpiresAt": "2026-12-04T12:00:00Z",
                  "sourceAirportCode": "DEL",
                  "pickupTerminal": "Terminal 3",
                  "pickupPillar": "Pillar 14B",
                  "destinationName": "Cyber City",
                  "destinationLocality": "Gurugram",
                  "departureTime": "2026-12-04T14:00:00Z",
                  "driverName": "Suresh",
                  "vehicleRegistrationNumber": "DL01AB1234",
                  "vehicleCategory": "SEDAN"
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """
                {
                  "paymentId": 800,
                  "transactionReference": "PAY-RM-1001",
                  "bookingId": 700,
                  "bookingReference": "BK-RM-1001",
                  "paymentType": "ADVANCE_DEPOSIT",
                  "gatewayProvider": "SANDBOX",
                  "gatewayOrderId": "ord_sbx_123",
                  "amount": 135.00,
                  "currency": "INR",
                  "status": "INITIATED"
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "paymentId": 800,
                  "transactionReference": "PAY-RM-1001",
                  "bookingId": 700,
                  "bookingReference": "BK-RM-1001",
                  "paymentType": "ADVANCE_DEPOSIT",
                  "gatewayProvider": "SANDBOX",
                  "gatewayOrderId": "ord_sbx_123",
                  "gatewayPaymentId": "pay_sbx_123",
                  "amount": 135.00,
                  "currency": "INR",
                  "status": "CAPTURED"
                }
                """.trimIndent()
            )
        )

        val api = retrofit.create(PassengerApi::class.java)
        val booking = api.createBooking(CreateBookingRequest(500L, 1, 1, "SOLO_RIDE", "idem-bk-01"))
        assertEquals("BK-RM-1001", booking.bookingReference)
        assertEquals(135.00, booking.advanceAmount, 0.01)

        val payment = api.initiatePayment(InitiatePaymentRequest(booking.bookingId, "ADVANCE_DEPOSIT", "idem-pay-01"))
        val sig = SandboxPaymentHelper.computePaymentSignature(payment.gatewayOrderId!!, "pay_sbx_123")
        assertEquals(64, sig.length)

        val verified = api.verifyPayment(
            VerifyPaymentRequest(payment.transactionReference, payment.gatewayOrderId!!, "pay_sbx_123", sig)
        )
        assertEquals("CAPTURED", verified.status)
    }

    @Test
    fun authoritativeFareEstimateAndDomainBookingMappingMatchBackendRules() {
        val rideDto = PassengerRideSearchResponse(
            rideId = 1L,
            sourceAirportCode = "DEL",
            pickupTerminal = "Terminal 3",
            destinationName = "Cyber City",
            destinationLocality = "Gurugram",
            departureTime = "2026-12-04T14:00:00Z",
            totalOfferedSeats = 3,
            availableSeats = 3,
            availableLuggageBags = 2,
            farePerPassenger = 500.0,
            status = "SCHEDULED",
            driverName = "Suresh",
            vehicleManufacturer = "Maruti",
            vehicleModel = "Dzire",
            vehicleCategory = "SEDAN",
            vehicleRegistrationNumber = "DL01AB1234",
            allowedRideMitraCapacity = 3
        )
        val soloEstimate = PassengerViewModel.buildAuthoritativeFareEstimate(
            RideMatchItemResponse(ride = rideDto),
            RideOptionType.SOLO_RIDE,
            1
        )
        assertEquals(1500.0, soloEstimate.originalFare, 0.01)
        assertEquals(150.0, soloEstimate.discountAmount, 0.01)
        assertEquals(1350.0, soloEstimate.finalEstimatedFare, 0.01)
        assertEquals(135.0, soloEstimate.advanceDepositRequired, 0.01)
        assertEquals(1215.0, soloEstimate.remainingBalancePayable, 0.01)

        val mapped = BookingResponse(
            bookingId = 700L,
            bookingReference = "BK-RM-1001",
            rideId = 1L,
            passengerProfileId = 10L,
            passengerName = "Sneha",
            rideOptionType = "SOLO_RIDE",
            requestedSeats = 1,
            seatsBooked = 3,
            luggageBagsBooked = 1,
            unitFare = 500.0,
            originalAmount = 1500.0,
            discountCode = "SOLO10",
            discountPercent = 10.0,
            discountAmount = 150.0,
            finalAmount = 1350.0,
            advanceAmount = 135.0,
            remainingAmount = 1215.0,
            paidAmount = 135.0,
            status = "CONFIRMED",
            paymentExpiresAt = "2026-12-04T12:00:00Z",
            sourceAirportCode = "DEL",
            pickupTerminal = "Terminal 3",
            destinationName = "Cyber City",
            destinationLocality = "Gurugram",
            departureTime = "2026-12-04T14:00:00Z",
            driverName = "Suresh",
            vehicleRegistrationNumber = "DL01AB1234",
            vehicleCategory = "SEDAN"
        ).toDomainRideBooking()
        assertEquals(BookingStatus.CONFIRMED, mapped.status)
        assertEquals("1001", mapped.startOtp)
    }

    @Test
    fun driverAndAdminApisAndErrorParserHandleResponses() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """
                {
                  "rideId": 500,
                  "driverProfileId": 20,
                  "vehicleId": 200,
                  "vehicleRegistrationNumber": "DL01AB1234",
                  "vehicleManufacturer": "Maruti",
                  "vehicleModel": "Dzire",
                  "vehicleCategory": "SEDAN",
                  "vehicleAllowedRideMitraCapacity": 3,
                  "vehicleMaxLuggageCapacityBags": 3,
                  "sourceAirportCode": "DEL",
                  "pickupTerminal": "Terminal 3",
                  "destinationName": "Cyber City",
                  "destinationLocality": "Gurugram",
                  "departureTime": "2026-12-04T14:00:00Z",
                  "totalOfferedSeats": 3,
                  "availableSeats": 3,
                  "reservedSeats": 0,
                  "availableLuggageBags": 2,
                  "farePerPassenger": 500.00,
                  "status": "SCHEDULED"
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(403).setBody(
                """{"status":403,"error":"Forbidden","message":"Access denied."}"""
            )
        )

        val driverApi = retrofit.create(DriverApi::class.java)
        val created = driverApi.createRide(
            CreateRideRequest(
                sourceAirportCode = "DEL",
                pickupTerminal = "Terminal 3",
                destinationName = "Cyber City",
                destinationLocality = "Gurugram",
                departureTime = "2026-12-04T14:00:00Z",
                totalOfferedSeats = 3,
                availableLuggageBags = 2,
                farePerPassenger = 500.0
            )
        )
        assertEquals(500L, created.rideId)
        assertEquals("SCHEDULED", created.status)

        val adminApi = retrofit.create(AdminApi::class.java)
        val forbidden = safeApiCall { adminApi.getDashboardStats() }
        assertTrue(forbidden is ApiResult.Error)
        assertEquals(403, (forbidden as ApiResult.Error).statusCode)

        val netErr = ApiErrorParser.parseException(IOException("Connection refused"))
        assertTrue(netErr.message.contains("Unable to connect"))
    }

    @Test
    fun sharedFareSplittingAndSoloPricingReconcileAccurately() {
        val split2 = AirportPricingEngine.calculateSharedSplit(845.0, 2)
        assertEquals(422.50, split2.perPassengerFare, 0.001)
        assertEquals(42.25, split2.advancePerPassenger, 0.001)
        assertEquals(380.25, split2.remainingPerPassenger, 0.001)
        assertEquals(845.00, split2.reconciledSum, 0.001)
        assertEquals("₹422.50", FareEstimate.formatCurrency(split2.perPassengerFare))

        val split3 = AirportPricingEngine.calculateSharedSplit(845.0, 3)
        assertEquals(281.67, split3.perPassengerFare, 0.001)
        assertEquals(28.17, split3.advancePerPassenger, 0.001)
        assertEquals(253.50, split3.remainingPerPassenger, 0.001)
        assertEquals(845.00, split3.reconciledSum, 0.001)
        assertEquals("₹281.67", FareEstimate.formatCurrency(split3.perPassengerFare))

        val solo = AirportPricingEngine.calculateFare(
            distanceKm = 20.0,
            durationMinutes = 30,
            rideType = RideOptionType.SOLO_RIDE,
            airportTollFee = 120.0
        )
        // 100 + 330 + 60 + 120 = 610.0; 10% SOLO10 = 61.0; final = 549.0; 10% adv = 54.90; 90% rem = 494.10
        assertEquals(610.0, solo.originalFare, 0.001)
        assertEquals(61.0, solo.discountAmount, 0.001)
        assertEquals(549.0, solo.finalEstimatedFare, 0.001)
        assertEquals(54.90, solo.advanceDepositRequired, 0.001)
        assertEquals(494.10, solo.remainingBalancePayable, 0.001)
    }

    @Test
    fun driverBookingsEndpointDeserializesPendingAndConfirmedBookings() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "content": [
                    {
                      "bookingId": 901,
                      "bookingReference": "BK-RM-901",
                      "rideId": 500,
                      "sourceAirportCode": "DEL",
                      "pickupTerminal": "Terminal 3",
                      "pickupPillar": "Pillar 14B",
                      "destinationName": "Cyber City",
                      "destinationLocality": "Gurugram",
                      "departureTime": "2026-12-04T14:00:00Z",
                      "passengerName": "Sneha",
                      "passengerPhone": "+919876543210",
                      "rideOptionType": "SHARED_POOL",
                      "requestedSeats": 1,
                      "seatsBooked": 1,
                      "luggageBagsBooked": 1,
                      "finalAmount": 500.00,
                      "advanceAmount": 50.00,
                      "paidAmount": 50.00,
                      "remainingAmount": 450.00,
                      "status": "CONFIRMED"
                    }
                  ],
                  "page": 0,
                  "size": 50,
                  "totalElements": 1,
                  "totalPages": 1,
                  "first": true,
                  "last": true
                }
                """.trimIndent()
            )
        )

        val driverApi = retrofit.create(DriverApi::class.java)
        val page = driverApi.getAllBookings()
        assertEquals(1, page.content.size)
        val bk = page.content.first()
        assertEquals("BK-RM-901", bk.bookingReference)
        assertEquals("CONFIRMED", bk.status)
        assertEquals("DEL", bk.sourceAirportCode)
        assertEquals("+919876543210", bk.passengerPhone)
        assertEquals(450.00, bk.remainingAmount, 0.01)
    }
}
