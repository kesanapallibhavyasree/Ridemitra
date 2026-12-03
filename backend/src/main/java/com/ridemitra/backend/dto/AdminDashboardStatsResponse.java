package com.ridemitra.backend.dto;

/**
 * Aggregated platform statistics for the RideMitra Admin Dashboard.
 */
public record AdminDashboardStatsResponse(
        long totalUsers,
        long totalPassengers,
        long totalDrivers,
        long totalAdmins,
        long activeUsers,
        long pendingUsers,
        long inactiveUsers,
        long blockedUsers,
        long verifiedPassengers,
        long pendingVerificationDrivers,
        long uploadedVerificationDrivers,
        long approvedDrivers,
        long rejectedDrivers,
        long suspendedDrivers,
        long expiredDrivers,
        long onlineDrivers,
        long registeredVehicles,
        long driversWithExpiredOrMissingLicense,
        long vehiclesWithExpiredDocuments,
        long totalCompletedPassengerRides,
        long totalCompletedDriverRides,
        boolean bookingsSupported,
        boolean paymentsSupported,
        String moduleNotice
) {}
