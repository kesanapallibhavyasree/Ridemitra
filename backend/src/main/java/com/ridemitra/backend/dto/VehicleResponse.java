package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.VehicleCategory;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Response DTO for driver vehicle specifications, N-1 RideMitra seat capacity, and regulatory validity.
 */
public record VehicleResponse(
        Long vehicleId,
        Long driverProfileId,
        String registrationNumber,
        String manufacturer,
        String model,
        Integer manufacturingYear,
        VehicleCategory vehicleCategory,
        int passengerCapacityExclDriver,
        int allowedRideMitraCapacity,
        int luggageCapacityBags,
        String vehicleFrontImageUrl,
        String vehicleRearImageUrl,
        String rcNumber,
        String rcDocumentUrl,
        String insurancePolicyNumber,
        LocalDate insuranceExpiryDate,
        String insuranceDocumentUrl,
        LocalDate pucExpiryDate,
        String pucDocumentUrl,
        LocalDate fitnessExpiryDate,
        String fitnessDocumentUrl,
        LocalDate commercialPermitExpiryDate,
        String commercialPermitDocumentUrl,
        boolean hasExpiredDocuments,
        List<String> expiredDocuments,
        Instant createdAt,
        Instant updatedAt
) {}
