package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.VehicleRequest;
import com.ridemitra.backend.dto.VehicleResponse;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Service managing authenticated driver commercial vehicle registration, retrieval,
 * updates, N-1 seat capacity calculation, and regulatory expiry validation.
 */
@Service
public class DriverVehicleService {

    private final DriverIdentityResolver driverIdentityResolver;
    private final DriverProfileRepository driverProfileRepository;
    private final VehicleRepository vehicleRepository;

    public DriverVehicleService(
            DriverIdentityResolver driverIdentityResolver,
            DriverProfileRepository driverProfileRepository,
            VehicleRepository vehicleRepository
    ) {
        this.driverIdentityResolver = driverIdentityResolver;
        this.driverProfileRepository = driverProfileRepository;
        this.vehicleRepository = vehicleRepository;
    }

    @Transactional(readOnly = true)
    public VehicleResponse getVehicle(String authenticatedEmail) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        DriverProfile profile = context.profile();

        Vehicle vehicle = findVehicleForDriver(profile);
        return toResponse(vehicle);
    }

    @Transactional
    public VehicleResponse addVehicle(String authenticatedEmail, VehicleRequest request) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        DriverProfile profile = context.profile();

        if (profile.getId() != null && vehicleRepository.existsByDriverProfileId(profile.getId())) {
            throw new InvalidRequestException("A vehicle is already registered for this driver profile.");
        }

        String normalizedPlate = normalizeAndValidatePlate(request.registrationNumber());
        if (vehicleRepository.existsByRegistrationNumber(normalizedPlate)) {
            throw new InvalidRequestException("Vehicle registration number is already registered.");
        }

        validateVehicleRegulatoryDates(request);

        Vehicle vehicle = new Vehicle(
                profile,
                normalizedPlate,
                "TEMP",
                "TEMP",
                request.manufacturingYear(),
                request.vehicleCategory(),
                request.passengerCapacityExclDriver(),
                request.luggageCapacityBags(),
                "TEMP",
                "TEMP",
                request.insuranceExpiryDate(),
                request.pucExpiryDate()
        );
        populateVehicleFromRequest(vehicle, normalizedPlate, request);

        Vehicle persisted = vehicleRepository.save(vehicle);
        return toResponse(persisted != null ? persisted : vehicle);
    }

    @Transactional
    public VehicleResponse updateVehicle(String authenticatedEmail, VehicleRequest request) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        DriverProfile profile = context.profile();
        Vehicle vehicle = findVehicleForDriver(profile);

        String normalizedPlate = normalizeAndValidatePlate(request.registrationNumber());
        if (!normalizedPlate.equals(vehicle.getRegistrationNumber())
                && vehicleRepository.existsByRegistrationNumber(normalizedPlate)) {
            throw new InvalidRequestException("Vehicle registration number is already registered.");
        }

        validateVehicleRegulatoryDates(request);

        String rcNumber = driverIdentityResolver.trimAndValidateLength(
                request.rcNumber(), 4, 30, "RC number"
        );
        String insurancePolicy = driverIdentityResolver.trimAndValidateLength(
                request.insurancePolicyNumber(), 3, 80, "Insurance policy number"
        );
        boolean complianceFieldsChanged = hasComplianceChange(vehicle, normalizedPlate, rcNumber, insurancePolicy, request);

        populateVehicleFromRequest(vehicle, normalizedPlate, request);

        if (complianceFieldsChanged && profile.getVerificationStatus() == DriverVerificationStatus.APPROVED) {
            profile.resetVerificationForReReview(
                    "Vehicle or regulatory documents updated; pending compliance re-review."
            );
            driverProfileRepository.save(profile);
        }

        Vehicle persisted = vehicleRepository.save(vehicle);
        return toResponse(persisted != null ? persisted : vehicle);
    }

    private void populateVehicleFromRequest(Vehicle vehicle, String normalizedPlate, VehicleRequest request) {
        String manufacturer = driverIdentityResolver.trimAndValidateLength(
                request.manufacturer(), 2, 60, "Vehicle manufacturer"
        );
        String model = driverIdentityResolver.trimAndValidateLength(
                request.model(), 1, 80, "Vehicle model"
        );
        String rcNumber = driverIdentityResolver.trimAndValidateLength(
                request.rcNumber(), 4, 30, "RC number"
        );
        String insurancePolicy = driverIdentityResolver.trimAndValidateLength(
                request.insurancePolicyNumber(), 3, 80, "Insurance policy number"
        );

        vehicle.setRegistrationNumber(normalizedPlate);
        vehicle.setManufacturer(manufacturer);
        vehicle.setModel(model);
        vehicle.setManufacturingYear(request.manufacturingYear());
        vehicle.setVehicleCategory(request.vehicleCategory());
        vehicle.setPassengerCapacityExclDriver(request.passengerCapacityExclDriver());
        vehicle.setLuggageCapacityBags(request.luggageCapacityBags());
        vehicle.setRcNumber(rcNumber);
        vehicle.setInsurancePolicyNumber(insurancePolicy);
        vehicle.setInsuranceExpiryDate(request.insuranceExpiryDate());
        vehicle.setPucExpiryDate(request.pucExpiryDate());
        applyOptionalDocuments(vehicle, request);
    }

    private Vehicle findVehicleForDriver(DriverProfile profile) {
        if (profile.getId() == null) {
            throw new ResourceNotFoundException("Vehicle not found for the authenticated driver.");
        }
        return vehicleRepository.findByDriverProfileId(profile.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found for the authenticated driver."));
    }

    private String normalizeAndValidatePlate(String rawPlate) {
        String normalized = Vehicle.normalizeRegistrationNumber(rawPlate);
        if (normalized == null || !normalized.matches("^[A-Z0-9]{6,13}$")) {
            throw new InvalidRequestException(
                    "Vehicle registration number must contain 6 to 13 alphanumeric characters (excluding spaces)."
            );
        }
        return normalized;
    }

    private void validateVehicleRegulatoryDates(VehicleRequest request) {
        LocalDate today = LocalDate.now();
        if (request.insuranceExpiryDate().isBefore(today)) {
            throw new InvalidRequestException("Motor insurance has expired and cannot be accepted.");
        }
        if (request.pucExpiryDate().isBefore(today)) {
            throw new InvalidRequestException("PUC certificate has expired and cannot be accepted.");
        }
        if (request.fitnessExpiryDate() != null && request.fitnessExpiryDate().isBefore(today)) {
            throw new InvalidRequestException("Fitness certificate has expired and cannot be accepted.");
        }
        if (request.commercialPermitExpiryDate() != null && request.commercialPermitExpiryDate().isBefore(today)) {
            throw new InvalidRequestException("Commercial permit has expired and cannot be accepted.");
        }
    }

    private void applyOptionalDocuments(Vehicle vehicle, VehicleRequest request) {
        vehicle.setVehicleFrontImageUrl(driverIdentityResolver.normalizeOptionalUrl(request.vehicleFrontImageUrl()));
        vehicle.setVehicleRearImageUrl(driverIdentityResolver.normalizeOptionalUrl(request.vehicleRearImageUrl()));
        vehicle.setRcDocumentUrl(driverIdentityResolver.normalizeOptionalUrl(request.rcDocumentUrl()));
        vehicle.setInsuranceDocumentUrl(driverIdentityResolver.normalizeOptionalUrl(request.insuranceDocumentUrl()));
        vehicle.setPucDocumentUrl(driverIdentityResolver.normalizeOptionalUrl(request.pucDocumentUrl()));
        vehicle.setFitnessExpiryDate(request.fitnessExpiryDate());
        vehicle.setFitnessDocumentUrl(driverIdentityResolver.normalizeOptionalUrl(request.fitnessDocumentUrl()));
        vehicle.setCommercialPermitExpiryDate(request.commercialPermitExpiryDate());
        vehicle.setCommercialPermitDocumentUrl(
                driverIdentityResolver.normalizeOptionalUrl(request.commercialPermitDocumentUrl())
        );
    }

    private boolean hasComplianceChange(
            Vehicle existing,
            String normalizedPlate,
            String rcNumber,
            String insurancePolicy,
            VehicleRequest request
    ) {
        return !Objects.equals(existing.getRegistrationNumber(), normalizedPlate)
                || existing.getPassengerCapacityExclDriver() != request.passengerCapacityExclDriver()
                || !Objects.equals(existing.getRcNumber(), rcNumber)
                || !Objects.equals(existing.getInsurancePolicyNumber(), insurancePolicy)
                || !Objects.equals(existing.getInsuranceExpiryDate(), request.insuranceExpiryDate())
                || !Objects.equals(existing.getPucExpiryDate(), request.pucExpiryDate())
                || !Objects.equals(existing.getFitnessExpiryDate(), request.fitnessExpiryDate())
                || !Objects.equals(existing.getCommercialPermitExpiryDate(), request.commercialPermitExpiryDate());
    }

    private VehicleResponse toResponse(Vehicle vehicle) {
        LocalDate today = LocalDate.now();
        List<String> expired = vehicle.getExpiredDocuments(today);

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
