package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.exception.InvalidRequestException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Commercial airport vehicle linked 1:1 to {@link DriverProfile}.
 * Enforces RideMitra's strict N-1 passenger seat capacity rule and tracks
 * mandatory regulatory expiry dates (Insurance, PUC, Fitness, Commercial Permit).
 */
@Entity
@Table(
        name = "vehicles",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_vehicles_driver_profile_id", columnNames = "driver_profile_id"),
                @UniqueConstraint(name = "uk_vehicles_registration_number", columnNames = "registration_number")
        }
)
public class Vehicle extends BaseEntity {

    @NotNull(message = "Associated driver profile is required.")
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "driver_profile_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_vehicle_driver_profile")
    )
    private DriverProfile driverProfile;

    @NotBlank(message = "Vehicle registration number is required.")
    @Pattern(
            regexp = "^[A-Z0-9]{6,13}$",
            message = "Vehicle registration number must be 6 to 13 alphanumeric characters."
    )
    @Column(name = "registration_number", nullable = false, length = 20)
    private String registrationNumber;

    @NotBlank(message = "Vehicle manufacturer is required.")
    @Size(min = 2, max = 60, message = "Vehicle manufacturer must be between 2 and 60 characters.")
    @Column(name = "manufacturer", nullable = false, length = 60)
    private String manufacturer;

    @NotBlank(message = "Vehicle model is required.")
    @Size(min = 1, max = 80, message = "Vehicle model must be between 1 and 80 characters.")
    @Column(name = "model", nullable = false, length = 80)
    private String model;

    @NotNull(message = "Manufacturing year is required.")
    @Min(value = 2005, message = "Vehicle manufacturing year must be 2005 or newer.")
    @Max(value = 2030, message = "Vehicle manufacturing year must not exceed 2030.")
    @Column(name = "manufacturing_year", nullable = false)
    private Integer manufacturingYear;

    @NotNull(message = "Vehicle category is required.")
    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_category", nullable = false, length = 20)
    private VehicleCategory vehicleCategory;

    @Min(value = 3, message = "Registered passenger seats (excluding driver) must be at least 3.")
    @Max(value = 8, message = "Registered passenger seats (excluding driver) must not exceed 8.")
    @Column(name = "passenger_capacity_excl_driver", nullable = false)
    private int passengerCapacityExclDriver;

    @Min(value = 1, message = "Luggage capacity must be at least 1 bag.")
    @Max(value = 6, message = "Luggage capacity must not exceed 6 bags.")
    @Column(name = "luggage_capacity_bags", nullable = false)
    private int luggageCapacityBags;

    @Size(max = 500, message = "Vehicle front image URL must not exceed 500 characters.")
    @Column(name = "vehicle_front_image_url", length = 500)
    private String vehicleFrontImageUrl;

    @Size(max = 500, message = "Vehicle rear image URL must not exceed 500 characters.")
    @Column(name = "vehicle_rear_image_url", length = 500)
    private String vehicleRearImageUrl;

    @NotBlank(message = "RC number is required.")
    @Size(min = 4, max = 30, message = "RC number must be between 4 and 30 characters.")
    @Column(name = "rc_number", nullable = false, length = 30)
    private String rcNumber;

    @Size(max = 500, message = "RC document URL must not exceed 500 characters.")
    @Column(name = "rc_document_url", length = 500)
    private String rcDocumentUrl;

    @NotBlank(message = "Insurance policy number is required.")
    @Size(min = 3, max = 80, message = "Insurance policy number must be between 3 and 80 characters.")
    @Column(name = "insurance_policy_number", nullable = false, length = 80)
    private String insurancePolicyNumber;

    @NotNull(message = "Insurance expiry date is required.")
    @Column(name = "insurance_expiry_date", nullable = false)
    private LocalDate insuranceExpiryDate;

    @Size(max = 500, message = "Insurance document URL must not exceed 500 characters.")
    @Column(name = "insurance_document_url", length = 500)
    private String insuranceDocumentUrl;

    @NotNull(message = "PUC expiry date is required.")
    @Column(name = "puc_expiry_date", nullable = false)
    private LocalDate pucExpiryDate;

    @Size(max = 500, message = "PUC document URL must not exceed 500 characters.")
    @Column(name = "puc_document_url", length = 500)
    private String pucDocumentUrl;

    @Column(name = "fitness_expiry_date")
    private LocalDate fitnessExpiryDate;

    @Size(max = 500, message = "Fitness document URL must not exceed 500 characters.")
    @Column(name = "fitness_document_url", length = 500)
    private String fitnessDocumentUrl;

    @Column(name = "commercial_permit_expiry_date")
    private LocalDate commercialPermitExpiryDate;

    @Size(max = 500, message = "Commercial permit document URL must not exceed 500 characters.")
    @Column(name = "commercial_permit_document_url", length = 500)
    private String commercialPermitDocumentUrl;

    protected Vehicle() {
        // Required by JPA
    }

    public Vehicle(
            DriverProfile driverProfile,
            String registrationNumber,
            String manufacturer,
            String model,
            Integer manufacturingYear,
            VehicleCategory vehicleCategory,
            int passengerCapacityExclDriver,
            int luggageCapacityBags,
            String rcNumber,
            String insurancePolicyNumber,
            LocalDate insuranceExpiryDate,
            LocalDate pucExpiryDate
    ) {
        setDriverProfile(driverProfile);
        setRegistrationNumber(registrationNumber);
        this.manufacturer = manufacturer;
        this.model = model;
        this.manufacturingYear = manufacturingYear;
        this.vehicleCategory = vehicleCategory;
        this.passengerCapacityExclDriver = passengerCapacityExclDriver;
        this.luggageCapacityBags = luggageCapacityBags;
        this.rcNumber = rcNumber;
        this.insurancePolicyNumber = insurancePolicyNumber;
        this.insuranceExpiryDate = insuranceExpiryDate;
        this.pucExpiryDate = pucExpiryDate;
    }

    /**
     * RideMitra strict N-1 seat capacity rule:
     * Maximum passengers = registered passenger seats excluding driver - 1 (minimum 1).
     */
    public int getAllowedRideMitraCapacity() {
        return Math.max(1, passengerCapacityExclDriver - 1);
    }

    /**
     * Inspects mandatory and optional regulatory dates against the given date.
     */
    public List<String> getExpiredDocuments(LocalDate referenceDate) {
        LocalDate effectiveDate = referenceDate != null ? referenceDate : LocalDate.now();
        List<String> expired = new ArrayList<>();

        if (insuranceExpiryDate != null && insuranceExpiryDate.isBefore(effectiveDate)) {
            expired.add("Motor Insurance expired on " + insuranceExpiryDate);
        }
        if (pucExpiryDate != null && pucExpiryDate.isBefore(effectiveDate)) {
            expired.add("PUC Certificate expired on " + pucExpiryDate);
        }
        if (fitnessExpiryDate != null && fitnessExpiryDate.isBefore(effectiveDate)) {
            expired.add("Fitness Certificate expired on " + fitnessExpiryDate);
        }
        if (commercialPermitExpiryDate != null && commercialPermitExpiryDate.isBefore(effectiveDate)) {
            expired.add("Commercial Permit expired on " + commercialPermitExpiryDate);
        }

        return expired;
    }

    public boolean hasExpiredDocuments(LocalDate referenceDate) {
        return !getExpiredDocuments(referenceDate).isEmpty();
    }

    public boolean hasRequiredRegulatoryDocumentsValid(LocalDate referenceDate) {
        return insuranceExpiryDate != null
                && pucExpiryDate != null
                && !hasExpiredDocuments(referenceDate);
    }

    public static String normalizeRegistrationNumber(String registrationNumber) {
        return registrationNumber == null
                ? null
                : registrationNumber.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    public DriverProfile getDriverProfile() {
        return driverProfile;
    }

    public void setDriverProfile(DriverProfile driverProfile) {
        if (driverProfile == null) {
            throw new InvalidRequestException("Vehicle must be associated with a driver profile.");
        }
        this.driverProfile = driverProfile;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public void setRegistrationNumber(String registrationNumber) {
        this.registrationNumber = normalizeRegistrationNumber(registrationNumber);
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public void setManufacturer(String manufacturer) {
        this.manufacturer = manufacturer;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public Integer getManufacturingYear() {
        return manufacturingYear;
    }

    public void setManufacturingYear(Integer manufacturingYear) {
        this.manufacturingYear = manufacturingYear;
    }

    public VehicleCategory getVehicleCategory() {
        return vehicleCategory;
    }

    public void setVehicleCategory(VehicleCategory vehicleCategory) {
        this.vehicleCategory = vehicleCategory;
    }

    public int getPassengerCapacityExclDriver() {
        return passengerCapacityExclDriver;
    }

    public void setPassengerCapacityExclDriver(int passengerCapacityExclDriver) {
        this.passengerCapacityExclDriver = passengerCapacityExclDriver;
    }

    public int getLuggageCapacityBags() {
        return luggageCapacityBags;
    }

    public void setLuggageCapacityBags(int luggageCapacityBags) {
        this.luggageCapacityBags = luggageCapacityBags;
    }

    public String getVehicleFrontImageUrl() {
        return vehicleFrontImageUrl;
    }

    public void setVehicleFrontImageUrl(String vehicleFrontImageUrl) {
        this.vehicleFrontImageUrl = vehicleFrontImageUrl;
    }

    public String getVehicleRearImageUrl() {
        return vehicleRearImageUrl;
    }

    public void setVehicleRearImageUrl(String vehicleRearImageUrl) {
        this.vehicleRearImageUrl = vehicleRearImageUrl;
    }

    public String getRcNumber() {
        return rcNumber;
    }

    public void setRcNumber(String rcNumber) {
        this.rcNumber = rcNumber;
    }

    public String getRcDocumentUrl() {
        return rcDocumentUrl;
    }

    public void setRcDocumentUrl(String rcDocumentUrl) {
        this.rcDocumentUrl = rcDocumentUrl;
    }

    public String getInsurancePolicyNumber() {
        return insurancePolicyNumber;
    }

    public void setInsurancePolicyNumber(String insurancePolicyNumber) {
        this.insurancePolicyNumber = insurancePolicyNumber;
    }

    public LocalDate getInsuranceExpiryDate() {
        return insuranceExpiryDate;
    }

    public void setInsuranceExpiryDate(LocalDate insuranceExpiryDate) {
        this.insuranceExpiryDate = insuranceExpiryDate;
    }

    public String getInsuranceDocumentUrl() {
        return insuranceDocumentUrl;
    }

    public void setInsuranceDocumentUrl(String insuranceDocumentUrl) {
        this.insuranceDocumentUrl = insuranceDocumentUrl;
    }

    public LocalDate getPucExpiryDate() {
        return pucExpiryDate;
    }

    public void setPucExpiryDate(LocalDate pucExpiryDate) {
        this.pucExpiryDate = pucExpiryDate;
    }

    public String getPucDocumentUrl() {
        return pucDocumentUrl;
    }

    public void setPucDocumentUrl(String pucDocumentUrl) {
        this.pucDocumentUrl = pucDocumentUrl;
    }

    public LocalDate getFitnessExpiryDate() {
        return fitnessExpiryDate;
    }

    public void setFitnessExpiryDate(LocalDate fitnessExpiryDate) {
        this.fitnessExpiryDate = fitnessExpiryDate;
    }

    public String getFitnessDocumentUrl() {
        return fitnessDocumentUrl;
    }

    public void setFitnessDocumentUrl(String fitnessDocumentUrl) {
        this.fitnessDocumentUrl = fitnessDocumentUrl;
    }

    public LocalDate getCommercialPermitExpiryDate() {
        return commercialPermitExpiryDate;
    }

    public void setCommercialPermitExpiryDate(LocalDate commercialPermitExpiryDate) {
        this.commercialPermitExpiryDate = commercialPermitExpiryDate;
    }

    public String getCommercialPermitDocumentUrl() {
        return commercialPermitDocumentUrl;
    }

    public void setCommercialPermitDocumentUrl(String commercialPermitDocumentUrl) {
        this.commercialPermitDocumentUrl = commercialPermitDocumentUrl;
    }
}
