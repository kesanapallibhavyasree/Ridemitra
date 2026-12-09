package com.ridemitra.app.domain.pricing

import com.ridemitra.app.domain.model.FareEstimate
import com.ridemitra.app.domain.model.RideOptionType
import kotlin.math.roundToInt

data class SharedFareSplit(
    val totalTripFare: Double,
    val sharingPassengers: Int,
    val perPassengerFare: Double,
    val lastPassengerAdjustedFare: Double,
    val advancePerPassenger: Double,
    val remainingPerPassenger: Double
) {
    val reconciledSum: Double
        get() = ((perPassengerFare * (sharingPassengers - 1) + lastPassengerAdjustedFare) * 100.0).roundToInt() / 100.0
}

/**
 * Dynamic Airport Pricing Engine for RideMitra.
 * Calculates transparent, non-random fares based on route distance, duration,
 * airport entry tolls, equal shared-ride splitting, and 10% SOLO10 promotional discounts.
 */
object AirportPricingEngine {

    // Standard Airport Mobility Rate Card
    const val BASE_AIRPORT_FLAG_DOWN = 100.0   // Fixed base fare for airport terminal departure
    const val RATE_PER_KM = 16.5              // Standard per kilometer rate
    const val RATE_PER_MINUTE = 2.0           // Travel time & congestion rate
    const val DEFAULT_AIRPORT_TOLL = 120.0    // Standard airport access fee

    // Platform Policy Constants
    const val SOLO_PROMOTIONAL_DISCOUNT_PERCENT = 0.10 // 10% Platform-funded solo discount
    const val ADVANCE_PAYMENT_RATIO = 0.10             // 10% Advance deposit required
    const val CANCELLATION_REFUND_RATIO = 0.05          // 5% of total ride fare refund if > 1 hr

    fun round2(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    /**
     * Divides a total shared ride fare among [sharingPassengers] with exact 2-decimal reconciliation.
     * Example: ₹845.00 / 2 = ₹422.50 each; ₹845.00 / 3 = ₹281.67 (2 riders) + ₹281.66 (3rd) = ₹845.00.
     */
    fun calculateSharedSplit(totalTripFare: Double, sharingPassengers: Int): SharedFareSplit {
        val count = sharingPassengers.coerceAtLeast(1)
        val total = round2(totalTripFare.coerceAtLeast(0.0))
        val perPassenger = round2(total / count)
        val adjustedLast = round2(total - perPassenger * (count - 1))
        val advance = round2(perPassenger * ADVANCE_PAYMENT_RATIO)
        val remaining = round2(perPassenger - advance)
        return SharedFareSplit(
            totalTripFare = total,
            sharingPassengers = count,
            perPassengerFare = perPassenger,
            lastPassengerAdjustedFare = adjustedLast,
            advancePerPassenger = advance,
            remainingPerPassenger = remaining
        )
    }

    /**
     * Calculates dynamic route fare estimate based on route distance, duration, and airport toll.
     * For SHARED_POOL, splits the total vehicle fare equally among [sharingPassengers] (default 2).
     */
    fun calculateFare(
        distanceKm: Double,
        durationMinutes: Int,
        rideType: RideOptionType,
        passengerCount: Int = 1,
        airportTollFee: Double = DEFAULT_AIRPORT_TOLL,
        sharingPassengers: Int = if (passengerCount >= 2) passengerCount else 2
    ): FareEstimate {
        val distanceCharge = round2(distanceKm * RATE_PER_KM)
        val timeCharge = round2(durationMinutes * RATE_PER_MINUTE)
        val fullTripVehicleFare = round2(BASE_AIRPORT_FLAG_DOWN + distanceCharge + timeCharge + airportTollFee)

        return when (rideType) {
            RideOptionType.SHARED_POOL -> {
                val split = calculateSharedSplit(fullTripVehicleFare, sharingPassengers)
                val perRiderFare = split.perPassengerFare
                val eligibleCancellationRefund = round2(perRiderFare * CANCELLATION_REFUND_RATIO)

                FareEstimate(
                    originalFare = perRiderFare,
                    discountAmount = 0.0,
                    finalEstimatedFare = perRiderFare,
                    advanceDepositRequired = split.advancePerPassenger,
                    remainingBalancePayable = split.remainingPerPassenger,
                    eligibleCancellationRefund = eligibleCancellationRefund,
                    routeDistanceKm = distanceKm,
                    routeDurationMinutes = durationMinutes,
                    isSolo = false,
                    baseFare = BASE_AIRPORT_FLAG_DOWN,
                    distanceCharge = distanceCharge,
                    timeCharge = timeCharge,
                    airportTollFee = airportTollFee,
                    isConfirmed = false,
                    sharingPassengerCount = split.sharingPassengers,
                    totalSharedTripFare = split.totalTripFare
                )
            }

            RideOptionType.SOLO_RIDE -> {
                val originalFare = fullTripVehicleFare
                val discountAmount = round2(originalFare * SOLO_PROMOTIONAL_DISCOUNT_PERCENT)
                val finalFare = round2(originalFare - discountAmount)

                val advanceDeposit = round2(finalFare * ADVANCE_PAYMENT_RATIO)
                val remainingBalance = round2(finalFare - advanceDeposit)
                val eligibleCancellationRefund = round2(finalFare * CANCELLATION_REFUND_RATIO)

                FareEstimate(
                    originalFare = originalFare,
                    discountAmount = discountAmount,
                    finalEstimatedFare = finalFare,
                    advanceDepositRequired = advanceDeposit,
                    remainingBalancePayable = remainingBalance,
                    eligibleCancellationRefund = eligibleCancellationRefund,
                    routeDistanceKm = distanceKm,
                    routeDurationMinutes = durationMinutes,
                    isSolo = true,
                    baseFare = BASE_AIRPORT_FLAG_DOWN,
                    distanceCharge = distanceCharge,
                    timeCharge = timeCharge,
                    airportTollFee = airportTollFee,
                    isConfirmed = false,
                    sharingPassengerCount = 1,
                    totalSharedTripFare = originalFare
                )
            }
        }
    }
}
