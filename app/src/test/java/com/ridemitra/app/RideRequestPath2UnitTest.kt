package com.ridemitra.app

import com.google.gson.Gson
import com.ridemitra.app.data.remote.api.DriverApi
import com.ridemitra.app.data.remote.api.PassengerApi
import com.ridemitra.app.domain.model.Destination
import com.ridemitra.app.domain.model.LuggageOption
import com.ridemitra.app.domain.model.RideOptionType
import com.ridemitra.app.domain.model.RidePreferences
import com.ridemitra.app.domain.model.indianAirportsList
import com.ridemitra.app.ui.viewmodel.DriverViewModel
import com.ridemitra.app.ui.viewmodel.PassengerViewModel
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
class RideRequestPath2UnitTest {

    private val mainDispatcher = UnconfinedTestDispatcher()
    private lateinit var server: MockWebServer
    private lateinit var passengerApi: PassengerApi
    private lateinit var driverApi: DriverApi
    private val recordedCalls = CopyOnWriteArrayList<String>()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        recordedCalls.clear()
        server = MockWebServer()
        server.start()
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(GsonConverterFactory.create(Gson()))
            .build()
        passengerApi = retrofit.create(PassengerApi::class.java)
        driverApi = retrofit.create(DriverApi::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    @Test
    fun path2RideRequestCreatesPendingAllocationRequiresExplicitPayAdvanceAndTracksAssignment() = runBlocking {
        val advancePaid = AtomicBoolean(false)
        val assigned = AtomicBoolean(false)

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                recordedCalls.add("${request.method} $path")
                return when {
                    request.method == "POST" && path == "/api/passenger/ride-requests" ->
                        MockResponse().setResponseCode(201).setBody(requestJson(paid = false, assigned = false))
                    request.method == "GET" && path.startsWith("/api/passenger/ride-requests?") ->
                        MockResponse().setResponseCode(200).setBody("""{"content":[${requestJson(advancePaid.get(), assigned.get())}],"page":0,"size":30,"totalElements":1,"totalPages":1,"first":true,"last":true}""")
                    request.method == "GET" && path.startsWith("/api/passenger/bookings?") ->
                        MockResponse().setResponseCode(200).setBody("""{"content":[],"page":0,"size":50,"totalElements":0,"totalPages":0,"first":true,"last":true}""")
                    request.method == "POST" && path == "/api/passenger/ride-requests/901/payments/initiate" ->
                        MockResponse().setResponseCode(201).setBody(
                            """{"paymentId":50,"transactionReference":"PAY-REQ-901","bookingId":null,"rideRequestId":901,"bookingReference":"REQ-RM-901","paymentType":"ADVANCE_DEPOSIT","gatewayProvider":"SANDBOX","gatewayOrderId":"ord_req_901","amount":42.25,"currency":"INR","status":"INITIATED"}"""
                        )
                    request.method == "POST" && path == "/api/passenger/payments/verify" -> {
                        advancePaid.set(true)
                        MockResponse().setResponseCode(200).setBody(
                            """{"paymentId":50,"transactionReference":"PAY-REQ-901","bookingId":null,"rideRequestId":901,"bookingReference":"REQ-RM-901","paymentType":"ADVANCE_DEPOSIT","gatewayProvider":"SANDBOX","gatewayOrderId":"ord_req_901","gatewayPaymentId":"pay_sbx_1","amount":42.25,"currency":"INR","status":"CAPTURED"}"""
                        )
                    }
                    request.method == "GET" && path == "/api/passenger/ride-requests/901" ->
                        MockResponse().setResponseCode(200).setBody(requestJson(advancePaid.get(), assigned.get()))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = PassengerViewModel(passengerApi)
        val del = indianAirportsList.first { it.code == "DEL" }
        val dest = Destination("DLF Cyber City", "Gurugram", 14.5, 24, "DEL")

        val createdLatch = CountDownLatch(1)
        vm.createRideRequest(
            airport = del,
            terminal = "Terminal 3",
            pillar = "Pillar 14B",
            destination = dest,
            preferences = RidePreferences(
                rideType = RideOptionType.SHARED_POOL,
                passengerCount = 1,
                luggage = LuggageOption.ONE_TROLLEY
            ),
            sharingPassengerCount = 2,
            idempotencyKey = "req-unit-1"
        ) {
            createdLatch.countDown()
        }
        assertTrue(createdLatch.await(3, TimeUnit.SECONDS))

        val createdState = vm.uiState.value.activeRideRequest!!
        assertEquals("DRIVER_ALLOCATION_PENDING", createdState.status)
        assertFalse(createdState.advancePaid)
        assertNull(createdState.assignedDriverName)
        assertTrue(recordedCalls.none { it.contains("payments/verify") })

        val paidLatch = CountDownLatch(1)
        vm.verifyRideRequestAdvancePayment(901L, "pay-req-901") {
            paidLatch.countDown()
        }
        assertTrue(paidLatch.await(3, TimeUnit.SECONDS))

        val awaitingDriverState = vm.uiState.value.activeRideRequest!!
        assertTrue(awaitingDriverState.advancePaid)
        assertEquals("DRIVER_ALLOCATION_PENDING", awaitingDriverState.status)
        assertNull(awaitingDriverState.assignedDriverName)

        // Simulate backend allocation to driver and passenger polling refresh
        assigned.set(true)
        vm.refreshRideRequestStatus(901L)
        val assignedState = withTimeout(3000) {
            vm.uiState.first { !it.isLoadingBookings && it.activeRideRequest?.status == "ASSIGNED" }
        }
        assertEquals("Vikram Driver", assignedState.activeRideRequest?.assignedDriverName)
        assertEquals("BK-RM-CONVERTED1", assignedState.activeRideRequest?.convertedBookingReference)
    }

    @Test
    fun driverViewModelLoadsAvailableRequestsAndMovesAcceptedRequestToBookings() = runBlocking {
        val accepted = AtomicBoolean(false)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path == "/api/driver/profile" -> MockResponse().setResponseCode(200).setBody("""{"userId":2,"driverProfileId":20,"fullName":"Vikram","email":"v@test.com","phoneNumber":"+919800000001","role":"DRIVER","accountStatus":"ACTIVE","verificationStatus":"APPROVED","available":true,"eligibleForBookings":true}""")
                    path == "/api/driver/verification" -> MockResponse().setResponseCode(200).setBody("""{"driverProfileId":20,"accountStatus":"ACTIVE","verificationStatus":"APPROVED","available":true,"eligibleForDispatch":true,"canAcceptRides":true,"vehicleRegistered":true}""")
                    path == "/api/driver/license" -> MockResponse().setResponseCode(200).setBody("""{"driverProfileId":20,"verificationStatus":"APPROVED"}""")
                    path == "/api/driver/vehicle" -> MockResponse().setResponseCode(200).setBody("""{"vehicleId":30,"driverProfileId":20,"registrationNumber":"DL01AB1234","manufacturer":"Maruti","model":"Dzire","manufacturingYear":2023,"vehicleCategory":"SEDAN","passengerCapacityExclDriver":4,"allowedRideMitraCapacity":3,"luggageCapacityBags":4,"rcNumber":"RC1","insurancePolicyNumber":"INS1","insuranceExpiryDate":"2028-01-01","pucExpiryDate":"2028-01-01"}""")
                    path.startsWith("/api/driver/rides?") -> MockResponse().setResponseCode(200).setBody("""{"content":[],"page":0,"size":30,"totalElements":0,"totalPages":0,"first":true,"last":true}""")
                    path.startsWith("/api/driver/bookings?") -> {
                        val content = if (accepted.get()) {
                            """[{"bookingId":77,"bookingReference":"BK-RM-CONVERTED1","rideId":55,"sourceAirportCode":"DEL","pickupTerminal":"Terminal 3","destinationName":"DLF Cyber City","destinationLocality":"Gurugram","departureTime":"2027-01-01T10:00:00Z","passengerName":"Asha","passengerPhone":"+919811122233","rideOptionType":"SHARED_POOL","requestedSeats":1,"seatsBooked":1,"luggageBagsBooked":1,"finalAmount":422.50,"advanceAmount":42.25,"paidAmount":42.25,"remainingAmount":380.25,"status":"CONFIRMED"}]"""
                        } else "[]"
                        MockResponse().setResponseCode(200).setBody("""{"content":$content,"page":0,"size":50,"totalElements":0,"totalPages":1,"first":true,"last":true}""")
                    }
                    request.method == "GET" && path == "/api/driver/ride-requests" -> {
                        val body = if (accepted.get()) "[]" else """[{"rideRequestId":901,"requestReference":"REQ-RM-901","passengerName":"Asha","sourceAirportCode":"DEL","pickupTerminal":"Terminal 3","pickupPillar":"Pillar 14B","destinationName":"DLF Cyber City","destinationLocality":"Gurugram","departureTime":"2027-01-01T10:00:00Z","rideOptionType":"SHARED_POOL","requestedSeats":1,"sharingPassengerCount":2,"requiredLuggageBags":1,"estimatedTotalFare":422.50,"advanceAmount":42.25,"remainingAmount":380.25,"driverEstimatedPayout":422.50,"status":"DRIVER_ALLOCATION_PENDING","advancePaid":true,"matchScore":94.0,"matchQualityLabel":"Excellent"}]"""
                        MockResponse().setResponseCode(200).setBody(body)
                    }
                    request.method == "POST" && path == "/api/driver/ride-requests/901/accept" -> {
                        accepted.set(true)
                        MockResponse().setResponseCode(200).setBody("""{"bookingId":77,"bookingReference":"BK-RM-CONVERTED1","rideId":55,"sourceAirportCode":"DEL","pickupTerminal":"Terminal 3","destinationName":"DLF Cyber City","destinationLocality":"Gurugram","departureTime":"2027-01-01T10:00:00Z","passengerName":"Asha","passengerPhone":"+919811122233","rideOptionType":"SHARED_POOL","requestedSeats":1,"seatsBooked":1,"luggageBagsBooked":1,"finalAmount":422.50,"advanceAmount":42.25,"paidAmount":42.25,"remainingAmount":380.25,"status":"CONFIRMED"}""")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = DriverViewModel(driverApi)
        vm.loadDriverData()
        val loadedState = withTimeout(3000) {
            vm.uiState.first { !it.isLoading && it.availableRideRequests.isNotEmpty() }
        }
        assertEquals(901L, loadedState.availableRideRequests.first().rideRequestId)

        val acceptLatch = CountDownLatch(1)
        vm.acceptRideRequest(901L) {
            acceptLatch.countDown()
        }
        assertTrue(acceptLatch.await(3, TimeUnit.SECONDS))

        val postAccept = withTimeout(3000) {
            vm.uiState.first { it.processingRequestId == null && it.allBookings.isNotEmpty() }
        }
        assertTrue(postAccept.availableRideRequests.isEmpty())
        assertEquals("CONFIRMED", postAccept.allBookings.first().status)
        assertEquals("BK-RM-CONVERTED1", postAccept.allBookings.first().bookingReference)
    }

    private fun requestJson(paid: Boolean, assigned: Boolean): String {
        val status = if (assigned) "ASSIGNED" else "DRIVER_ALLOCATION_PENDING"
        val driverJson = if (assigned) {
            """
            ,"assignedDriverName": "Vikram Driver",
            "assignedDriverRating": 4.9,
            "assignedDriverPhone": "+919800000001",
            "assignedVehicleModel": "Maruti Dzire",
            "assignedVehicleRegistration": "DL01AB1234",
            "assignedVehicleCategory": "SEDAN",
            "assignedRideId": 55,
            "convertedBookingId": 77,
            "convertedBookingReference": "BK-RM-CONVERTED1"
            """.trimIndent()
        } else ""
        return """
            {
              "rideRequestId": 901,
              "requestReference": "REQ-RM-901",
              "passengerProfileId": 10,
              "passengerName": "Asha",
              "sourceAirportCode": "DEL",
              "pickupTerminal": "Terminal 3",
              "pickupPillar": "Pillar 14B",
              "destinationName": "DLF Cyber City",
              "destinationLocality": "Gurugram",
              "departureTime": "2027-01-01T10:00:00Z",
              "rideOptionType": "SHARED_POOL",
              "requestedSeats": 1,
              "sharingPassengerCount": 2,
              "requiredLuggageBags": 1,
              "unitFare": 422.50,
              "originalAmount": 422.50,
              "discountAmount": 0.0,
              "finalAmount": 422.50,
              "advanceAmount": 42.25,
              "remainingAmount": 380.25,
              "paidAmount": ${if (paid) 42.25 else 0.0},
              "advancePaid": $paid,
              "status": "$status",
              "paymentExpiresAt": "2027-01-01T09:00:00Z",
              "allocationExpiresAt": ${if (paid) "\"2027-01-01T09:30:00Z\"" else "null"}
              $driverJson
            }
        """.trimIndent()
    }
}
