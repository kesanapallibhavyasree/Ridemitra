package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.Vehicle;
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
) {
    public static VehicleResponse from(Vehicle vehicle, LocalDate referenceDate) {
        LocalDate effectiveDate = referenceDate != null ? referenceDate : LocalDate.now();
        List<String> expired = vehicle.getExpiredDocuments(effectiveDate);

        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getDriverProfile().getId(),
                vehicle.getRegistrationNumber(),
                vehicle.getManufacturer(),
                vehicle.getModel(),
                vehicle.getManufacturingYear(),
                vehicle.getVehicleCategory(),
                vehicle.getPassengerCapacityExclDriver(),
                vehicle.getAllowedRideMitraCapacity(),
                vehicle.getLuggageCapacityBags(),
                vehicle.getVehicleFrontImageUrl(),
                vehicle.getVehicleRearImageUrl(),
                vehicle.getRcNumber(),
                vehicle.getRcDocumentUrl(),
                vehicle.getInsurancePolicyNumber(),
                vehicle.getInsuranceExpiryDate(),
                vehicle.getInsuranceDocumentUrl(),
                vehicle.getPucExpiryDate(),
                vehicle.getPucDocumentUrl(),
                vehicle.getFitnessExpiryDate(),
                vehicle.getFitnessDocumentUrl(),
                vehicle.getCommercialPermitExpiryDate(),
                vehicle.getCommercialPermitDocumentUrl(),
                !expired.isEmpty(),
                expired,
                vehicle.getCreatedAt(),
                vehicle.getUpdatedAt()
        );
    }
}
