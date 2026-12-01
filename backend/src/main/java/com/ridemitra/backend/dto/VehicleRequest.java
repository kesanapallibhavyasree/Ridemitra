package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.VehicleCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Request DTO for registering or updating a driver's commercial vehicle and regulatory documents.
 */
public record VehicleRequest(
        @NotBlank(message = "Vehicle registration number is required.")
        @Pattern(
                regexp = "^[A-Za-z0-9 ]{6,20}$",
                message = "Vehicle registration number must contain alphanumeric characters (6 to 13 excluding spaces)."
        )
        String registrationNumber,

        @NotBlank(message = "Vehicle manufacturer is required.")
        @Size(min = 2, max = 60, message = "Vehicle manufacturer must be between 2 and 60 characters.")
        String manufacturer,

        @NotBlank(message = "Vehicle model is required.")
        @Size(min = 1, max = 80, message = "Vehicle model must be between 1 and 80 characters.")
        String model,

        @NotNull(message = "Manufacturing year is required.")
        @Min(value = 2005, message = "Vehicle manufacturing year must be 2005 or newer.")
        @Max(value = 2030, message = "Vehicle manufacturing year must not exceed 2030.")
        Integer manufacturingYear,

        @NotNull(message = "Vehicle category is required.")
        VehicleCategory vehicleCategory,

        @NotNull(message = "Registered passenger seat capacity (excluding driver) is required.")
        @Min(value = 3, message = "Registered passenger seats (excluding driver) must be at least 3.")
        @Max(value = 8, message = "Registered passenger seats (excluding driver) must not exceed 8.")
        Integer passengerCapacityExclDriver,

        @NotNull(message = "Luggage capacity is required.")
        @Min(value = 1, message = "Luggage capacity must be at least 1 bag.")
        @Max(value = 6, message = "Luggage capacity must not exceed 6 bags.")
        Integer luggageCapacityBags,

        @Size(max = 500, message = "Vehicle front image URL must not exceed 500 characters.")
        String vehicleFrontImageUrl,

        @Size(max = 500, message = "Vehicle rear image URL must not exceed 500 characters.")
        String vehicleRearImageUrl,

        @NotBlank(message = "RC number is required.")
        @Size(min = 4, max = 30, message = "RC number must be between 4 and 30 characters.")
        String rcNumber,

        @Size(max = 500, message = "RC document URL must not exceed 500 characters.")
        String rcDocumentUrl,

        @NotBlank(message = "Insurance policy number is required.")
        @Size(min = 3, max = 80, message = "Insurance policy number must be between 3 and 80 characters.")
        String insurancePolicyNumber,

        @NotNull(message = "Motor insurance expiry date is required.")
        LocalDate insuranceExpiryDate,

        @Size(max = 500, message = "Insurance document URL must not exceed 500 characters.")
        String insuranceDocumentUrl,

        @NotNull(message = "PUC expiry date is required.")
        LocalDate pucExpiryDate,

        @Size(max = 500, message = "PUC document URL must not exceed 500 characters.")
        String pucDocumentUrl,

        LocalDate fitnessExpiryDate,

        @Size(max = 500, message = "Fitness document URL must not exceed 500 characters.")
        String fitnessDocumentUrl,

        LocalDate commercialPermitExpiryDate,

        @Size(max = 500, message = "Commercial permit document URL must not exceed 500 characters.")
        String commercialPermitDocumentUrl
) {}
