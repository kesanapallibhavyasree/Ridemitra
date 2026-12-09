package com.ridemitra.app

import com.google.gson.Gson
import com.ridemitra.app.data.remote.api.PassengerApi
import com.ridemitra.app.domain.model.LuggageOption
import com.ridemitra.app.domain.model.RideOptionType
import com.ridemitra.app.navigation.Screen
import com.ridemitra.app.ui.screens.passenger.PassengerSubScreen
import com.ridemitra.app.ui.viewmodel.PassengerViewModel
import com.ridemitra.app.ui.viewmodel.toDomainRideBooking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalCoroutinesApi::class)
class PassengerViewModelPaymentTest {

    private val mainDispatcher = UnconfinedTestDispatcher()
    private lateinit var server: MockWebServer
    private lateinit var passengerApi: PassengerApi
    private val recordedRequests = CopyOnWriteArrayList<String>()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        recordedRequests.clear()
        server = MockWebServer()
        server.start()
        passengerApi = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(GsonConverterFactory.create(Gson()))
            .build()
            .create(PassengerApi::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    @Test
    fun bookingCreationRemainsPendingPaymentAndDoesNotVerifyPaymentAutomatically() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                recordedRequests.add("${request.method} $path")
                return when {
                    request.method == "POST" && path == "/api/passenger/bookings" ->
                        MockResponse().setResponseCode(201).setBody(bookingJson(status = "PENDING_PAYMENT", paid = 0.0))
                    request.method == "GET" && path.startsWith("/api/passenger/bookings") ->
                        MockResponse().setResponseCode(200).setBody(bookingsPageJson(bookingJson("PENDING_PAYMENT", 0.0)))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val viewModel = PassengerViewModel(passengerApi)
        val latch = CountDownLatch(1)
        var createdStatus: String? = null

        viewModel.createPendingBooking(
            rideId = 500L,
            requestedSeats = 1,
            luggage = LuggageOption.ONE_TROLLEY,
            rideType = RideOptionType.SHARED_POOL,
            idempotencyKey = "bk-test-1"
        ) { booking ->
            createdStatus = booking.status
            latch.countDown()
        }

        assertTrue(latch.await(3, TimeUnit.SECONDS))
        assertEquals("PENDING_PAYMENT", createdStatus)

        val state = withTimeout(3000) {
            viewModel.uiState.first { !it.isCreatingBooking && it.pendingBooking != null }
        }
        assertEquals("PENDING_PAYMENT", state.pendingBooking?.status)
        assertNull(state.confirmedBooking)
        assertNull(state.initiatedPayment)
        assertFalse(recordedRequests.any { it.contains("/payments/initiate") })
        assertFalse(recordedRequests.any { it.contains("/payments/verify") })
    }

    @Test
    fun paymentInitiationKeepsBookingPendingPaymentUntilExplicitPassengerAction() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                recordedRequests.add("${request.method} $path")
                return when {
                    request.method == "GET" && path == "/api/passenger/bookings/700" ->
                        MockResponse().setResponseCode(200).setBody(bookingJson("PENDING_PAYMENT", 0.0))
                    request.method == "GET" && path == "/api/passenger/bookings/700/payment" ->
                        MockResponse().setResponseCode(200).setBody("[]")
                    request.method == "POST" && path == "/api/passenger/payments/initiate" ->
                        MockResponse().setResponseCode(201).setBody(paymentJson("INITIATED"))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val viewModel = PassengerViewModel(passengerApi)
        viewModel.initiateAdvancePaymentOrder(700L, "pay-adv-700")

        val state = withTimeout(3000) {
            viewModel.uiState.first { !it.isInitiatingPayment && it.initiatedPayment != null }
        }
        assertEquals("INITIATED", state.initiatedPayment?.status)
        assertEquals("SANDBOX", state.initiatedPayment?.gatewayProvider)
        assertEquals("PENDING_PAYMENT", state.pendingBooking?.status)
        assertNull(state.confirmedBooking)
        assertTrue(recordedRequests.any { it == "POST /api/passenger/payments/initiate" })
        assertFalse(recordedRequests.any { it.contains("/payments/verify") })
    }

    @Test
    fun explicitVerifyAdvancePaymentConfirmsBookingWithHmacSignature() = runBlocking {
        val paymentCaptured = AtomicBoolean(false)
        var capturedVerifyBody: String? = null

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                recordedRequests.add("${request.method} $path")
                return when {
                    request.method == "POST" && path == "/api/passenger/payments/initiate" ->
                        MockResponse().setResponseCode(201).setBody(paymentJson("INITIATED"))
                    request.method == "POST" && path == "/api/passenger/payments/verify" -> {
                        capturedVerifyBody = request.body.readUtf8()
                        paymentCaptured.set(true)
                        MockResponse().setResponseCode(200).setBody(paymentJson("CAPTURED"))
                    }
                    request.method == "GET" && path == "/api/passenger/bookings/700" -> {
                        val st = if (paymentCaptured.get()) "CONFIRMED" else "PENDING_PAYMENT"
                        val paid = if (paymentCaptured.get()) 50.0 else 0.0
                        MockResponse().setResponseCode(200).setBody(bookingJson(st, paid))
                    }
                    request.method == "GET" && path == "/api/passenger/bookings/700/payment" ->
                        MockResponse().setResponseCode(200).setBody("[]")
                    request.method == "GET" && path.startsWith("/api/passenger/bookings?") -> {
                        val st = if (paymentCaptured.get()) "CONFIRMED" else "PENDING_PAYMENT"
                        val paid = if (paymentCaptured.get()) 50.0 else 0.0
                        MockResponse().setResponseCode(200).setBody(bookingsPageJson(bookingJson(st, paid)))
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val viewModel = PassengerViewModel(passengerApi)
        viewModel.initiateAdvancePaymentOrder(700L, "pay-adv-700")
        withTimeout(3000) {
            viewModel.uiState.first { !it.isInitiatingPayment && it.initiatedPayment != null }
        }

        // Before explicit tap, verify must not have been called
        assertFalse(recordedRequests.any { it.contains("/payments/verify") })

        val confirmedLatch = CountDownLatch(1)
        var confirmedStatus: String? = null
        viewModel.verifyAdvancePayment(700L, "pay-adv-700") { booking ->
            confirmedStatus = booking.status
            confirmedLatch.countDown()
        }

        assertTrue(confirmedLatch.await(3, TimeUnit.SECONDS))
        assertEquals("CONFIRMED", confirmedStatus)
        assertNotNull(capturedVerifyBody)
        assertTrue(capturedVerifyBody!!.contains("\"gatewayOrderId\":\"ord_sbx_700\""))

        val finalState = withTimeout(3000) {
            viewModel.uiState.first { !it.isVerifyingPayment && it.confirmedBooking != null }
        }
        assertEquals("CONFIRMED", finalState.confirmedBooking?.status)
        assertEquals(50.0, finalState.confirmedBooking!!.paidAmount, 0.01)
        assertEquals("CAPTURED", finalState.lastPayment?.status)
        assertNull(finalState.pendingBooking)
    }

    @Test
    fun failedPaymentVerificationDoesNotConfirmBooking() = runBlocking {
        val failedOnce = AtomicBoolean(false)

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    request.method == "POST" && path == "/api/passenger/payments/initiate" ->
                        MockResponse().setResponseCode(201).setBody(paymentJson("INITIATED"))
                    request.method == "POST" && path == "/api/passenger/payments/verify" -> {
                        failedOnce.set(true)
                        MockResponse().setResponseCode(400).setBody(
                            """{"status":400,"error":"Bad Request","message":"Invalid payment gateway signature."}"""
                        )
                    }
                    request.method == "GET" && path == "/api/passenger/bookings/700" -> {
                        val st = if (failedOnce.get()) "CANCELLED" else "PENDING_PAYMENT"
                        MockResponse().setResponseCode(200).setBody(bookingJson(st, 0.0))
                    }
                    request.method == "GET" && path == "/api/passenger/bookings/700/payment" -> {
                        val body = if (failedOnce.get()) {
                            "[${paymentJson("FAILED", failureReason = "Invalid gateway HMAC signature.")}]"
                        } else {
                            "[]"
                        }
                        MockResponse().setResponseCode(200).setBody(body)
                    }
                    request.method == "GET" && path.startsWith("/api/passenger/bookings?") ->
                        MockResponse().setResponseCode(200).setBody(bookingsPageJson(bookingJson("CANCELLED", 0.0)))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val viewModel = PassengerViewModel(passengerApi)
        viewModel.initiateAdvancePaymentOrder(700L, "pay-adv-700")
        withTimeout(3000) {
            viewModel.uiState.first { !it.isInitiatingPayment && it.initiatedPayment != null }
        }

        val confirmedCalled = AtomicBoolean(false)
        viewModel.verifyAdvancePayment(700L, "pay-adv-700") {
            confirmedCalled.set(true)
        }

        val failedState = withTimeout(3000) {
            viewModel.uiState.first { !it.isVerifyingPayment && it.paymentFailureReason != null }
        }
        assertFalse(confirmedCalled.get())
        assertNull(failedState.confirmedBooking)
        assertEquals("FAILED", failedState.initiatedPayment?.status)
        assertEquals("CANCELLED", failedState.pendingBooking?.status)
        assertTrue(failedState.paymentFailureReason!!.contains("Invalid payment gateway signature"))
    }

    @Test
    fun paymentScreenPrecedesBookingConfirmationAndResumesPendingBookingSafely() {
        val paymentOrd = PassengerSubScreen.PAYMENT.ordinal
        val confirmOrd = PassengerSubScreen.BOOKING_CONFIRMATION.ordinal
        assertTrue(paymentOrd < confirmOrd)
        assertEquals("passenger_advance_payment", Screen.Payment.route)

        val viewModel = PassengerViewModel(passengerApi)
        val pending = com.google.gson.Gson().fromJson(
            bookingJson("PENDING_PAYMENT", 0.0),
            com.ridemitra.app.data.remote.dto.BookingResponse::class.java
        )
        viewModel.setPendingBookingForPayment(pending)
        val state = viewModel.uiState.value
        assertEquals("PENDING_PAYMENT", state.pendingBooking?.status)
        assertNull(state.confirmedBooking)
    }

    @Test
    fun bookingReferenceAndRemainingBalanceMapConsistentlyAndStaleCancelledCreateIsRejected() = runBlocking {
        val stale250Paid = com.google.gson.Gson().fromJson(
            bookingJson("CONFIRMED", 250.0).replace("BK-RM-700", "BK-RM-7ED27437B1A4"),
            com.ridemitra.app.data.remote.dto.BookingResponse::class.java
        )
        val domain250 = stale250Paid.toDomainRideBooking()
        assertEquals("BK-RM-7ED27437B1A4", domain250.bookingReference)
        assertEquals(250.0, domain250.fareEstimate.remainingBalancePayable, 0.01)
        assertEquals(25.0, domain250.fareEstimate.eligibleCancellationRefund, 0.01)

        val cappedRefundBooking = com.google.gson.Gson().fromJson(
            bookingJson("CONFIRMED", 20.0),
            com.ridemitra.app.data.remote.dto.BookingResponse::class.java
        ).toDomainRideBooking()
        assertEquals(480.0, cappedRefundBooking.fareEstimate.remainingBalancePayable, 0.01)
        assertEquals(20.0, cappedRefundBooking.fareEstimate.eligibleCancellationRefund, 0.01)

        // If backend idempotency returns an already-CANCELLED booking on createPendingBooking, ViewModel must block advancing
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    request.method == "POST" && path == "/api/passenger/bookings" ->
                        MockResponse().setResponseCode(201).setBody(bookingJson("CANCELLED", 0.0))
                    request.method == "GET" && path.startsWith("/api/passenger/bookings") ->
                        MockResponse().setResponseCode(200).setBody(bookingsPageJson(bookingJson("CANCELLED", 0.0)))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val viewModel = PassengerViewModel(passengerApi)
        val onSuccessCalled = AtomicBoolean(false)
        viewModel.createPendingBooking(
            rideId = 500L,
            requestedSeats = 1,
            luggage = LuggageOption.ONE_TROLLEY,
            rideType = RideOptionType.SHARED_POOL,
            idempotencyKey = "bk-stale-cancelled"
        ) {
            onSuccessCalled.set(true)
        }
        val blockedState = withTimeout(3000) {
            viewModel.uiState.first { !it.isCreatingBooking && it.errorMessage != null }
        }
        assertFalse(onSuccessCalled.get())
        assertNull(blockedState.pendingBooking)
        assertNull(blockedState.confirmedBooking)
    }

    @Test
    fun cancellationClearsConfirmedBookingUpdatesMyRidesAndStoresRefund() = runBlocking {
        val cancelled = AtomicBoolean(false)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    request.method == "POST" && path == "/api/passenger/bookings/700/cancel" -> {
                        cancelled.set(true)
                        MockResponse().setResponseCode(200).setBody(
                            """
                            {
                              "booking": ${bookingJson("CANCELLED", 50.0).replace("BK-RM-700", "BK-RM-7ED27437B1A4")},
                              "refund": {
                                "refundId": 900,
                                "refundReference": "RFD-RM-700",
                                "bookingId": 700,
                                "bookingReference": "BK-RM-7ED27437B1A4",
                                "paymentId": 800,
                                "refundAmount": 25.00,
                                "refundPercentage": 5.00,
                                "status": "PROCESSED"
                              },
                              "message": "Booking cancelled, reserved seats released, and refund status is PROCESSED."
                            }
                            """.trimIndent()
                        )
                    }
                    request.method == "GET" && path.startsWith("/api/passenger/bookings") -> {
                        val st = if (cancelled.get()) "CANCELLED" else "CONFIRMED"
                        MockResponse().setResponseCode(200).setBody(
                            bookingsPageJson(bookingJson(st, 50.0).replace("BK-RM-700", "BK-RM-7ED27437B1A4"))
                        )
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val viewModel = PassengerViewModel(passengerApi)
        val cancelLatch = CountDownLatch(1)
        viewModel.cancelBooking(700L, "Flight delayed by airline.") {
            cancelLatch.countDown()
        }
        assertTrue(cancelLatch.await(3, TimeUnit.SECONDS))

        val state = withTimeout(3000) {
            viewModel.uiState.first {
                !it.isLoadingBookings &&
                    it.refundsByBookingId[700L] != null &&
                    it.bookings.any { b -> b.status == "CANCELLED" }
            }
        }
        assertNull(state.confirmedBooking)
        assertEquals("CANCELLED", state.bookings.first().status)
        assertEquals("BK-RM-7ED27437B1A4", state.bookings.first().bookingReference)
        assertEquals(25.0, state.refundsByBookingId[700L]!!.refundAmount, 0.01)
        assertEquals("PROCESSED", state.refundsByBookingId[700L]!!.status)
    }

    private fun bookingJson(status: String, paid: Double): String = """
        {
          "bookingId": 700,
          "bookingReference": "BK-RM-700",
          "rideId": 500,
          "passengerProfileId": 10,
          "passengerName": "Sneha",
          "rideOptionType": "SHARED_POOL",
          "requestedSeats": 1,
          "seatsBooked": 1,
          "luggageBagsBooked": 1,
          "unitFare": 500.00,
          "originalAmount": 500.00,
          "discountPercent": 0.00,
          "discountAmount": 0.00,
          "finalAmount": 500.00,
          "advanceAmount": 50.00,
          "remainingAmount": 450.00,
          "paidAmount": $paid,
          "status": "$status",
          "paymentExpiresAt": "2026-12-06T12:40:00Z",
          "sourceAirportCode": "DEL",
          "pickupTerminal": "Terminal 3",
          "pickupPillar": "Pillar 14B",
          "destinationName": "DLF Cyber City",
          "destinationLocality": "Gurugram",
          "departureTime": "2026-12-06T14:00:00Z",
          "driverName": "Suresh",
          "vehicleRegistrationNumber": "DL01AB1234",
          "vehicleCategory": "SEDAN"
        }
    """.trimIndent()

    private fun paymentJson(status: String, failureReason: String? = null): String {
        val reasonJson = failureReason?.let { "\"failureReason\":\"$it\"," } ?: ""
        return """
            {
              "paymentId": 800,
              "transactionReference": "PAY-RM-700",
              "bookingId": 700,
              "bookingReference": "BK-RM-700",
              "paymentType": "ADVANCE_DEPOSIT",
              "gatewayProvider": "SANDBOX",
              "gatewayOrderId": "ord_sbx_700",
              $reasonJson
              "amount": 50.00,
              "currency": "INR",
              "status": "$status"
            }
        """.trimIndent()
    }

    private fun bookingsPageJson(itemJson: String): String = """
        {
          "content": [$itemJson],
          "page": 0,
          "size": 50,
          "totalElements": 1,
          "totalPages": 1,
          "first": true,
          "last": true
        }
    """.trimIndent()
}
