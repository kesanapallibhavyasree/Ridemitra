package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DriverAndVehicleEntityTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void initValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void vehicleCalculatesNMinusOneCapacityAndNormalizesPlate() {
        DriverProfile driverProfile = createDriverProfile();
        Vehicle sedan = new Vehicle(
                driverProfile,
                " ka 01 mj 4829 ",
                "Toyota",
                "Etios",
                2022,
                VehicleCategory.SEDAN,
                4,
                3,
                "KA01MJ4829",
                "POL-12345",
                LocalDate.now().plusYears(1),
                LocalDate.now().plusMonths(6)
        );

        assertTrue(validator.validate(sedan).isEmpty());
        assertEquals("KA01MJ4829", sedan.getRegistrationNumber());
        assertEquals(3, sedan.getAllowedRideMitraCapacity());

        sedan.setPassengerCapacityExclDriver(6);
        assertEquals(5, sedan.getAllowedRideMitraCapacity());

        sedan.setPassengerCapacityExclDriver(7);
        assertEquals(6, sedan.getAllowedRideMitraCapacity());
    }

    @Test
    void vehicleDetectsExpiredRegulatoryDocuments() {
        DriverProfile driverProfile = createDriverProfile();
        Vehicle vehicle = new Vehicle(
                driverProfile,
                "KA01MJ4829",
                "Toyota",
                "Etios",
                2022,
                VehicleCategory.SEDAN,
                4,
                3,
                "KA01MJ4829",
                "POL-12345",
                LocalDate.now().minusDays(1),
                LocalDate.now().minusDays(2)
        );
        vehicle.setFitnessExpiryDate(LocalDate.now().minusDays(3));
        vehicle.setCommercialPermitExpiryDate(LocalDate.now().plusMonths(6));

        List<String> expired = vehicle.getExpiredDocuments(LocalDate.now());
        assertEquals(3, expired.size());
        assertTrue(vehicle.hasExpiredDocuments(LocalDate.now()));
        assertFalse(vehicle.hasRequiredRegulatoryDocumentsValid(LocalDate.now()));
    }

    @Test
    void vehicleBeanValidationRejectsInvalidSpecsAndBlankFields() {
        DriverProfile driverProfile = createDriverProfile();
        Vehicle invalid = new Vehicle(
                driverProfile,
                "AB",
                " ",
                "",
                1999,
                null,
                2,
                8,
                " ",
                " ",
                null,
                null
        );

        Set<ConstraintViolation<Vehicle>> violations = validator.validate(invalid);
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("registrationNumber")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("manufacturer")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("model")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("manufacturingYear")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("vehicleCategory")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("passengerCapacityExclDriver")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("luggageCapacityBags")));
    }

    @Test
    void driverProfileResetVerificationRevertsApprovedStatusAndMasksPan() {
        DriverProfile driverProfile = createDriverProfile();
        driverProfile.setPanNumber("abcde1234f");
        driverProfile.approve("Verified", Instant.now());
        driverProfile.setAvailable(true);

        assertEquals("ABCDE1234F", driverProfile.getPanNumber());
        assertEquals("XXXXXX234F", driverProfile.getMaskedPanNumber());
        assertEquals(DriverVerificationStatus.APPROVED, driverProfile.getVerificationStatus());
        assertTrue(driverProfile.isAvailable());

        driverProfile.resetVerificationForReReview("License renewed");

        assertEquals(DriverVerificationStatus.PENDING_REVIEW, driverProfile.getVerificationStatus());
        assertFalse(driverProfile.isAvailable());
        assertNull(driverProfile.getVerifiedAt());
        assertEquals("License renewed", driverProfile.getVerificationRemarks());
    }

    @Test
    void vehicleEntityMetadataConstraintsAreConfiguredCorrectly() {
        assertTrue(BaseEntity.class.isAssignableFrom(Vehicle.class));
        Table table = Vehicle.class.getAnnotation(Table.class);
        assertEquals("vehicles", table.name());
        assertTrue(Arrays.stream(table.uniqueConstraints())
                .map(UniqueConstraint::columnNames)
                .flatMap(Arrays::stream)
                .toList()
                .containsAll(List.of("driver_profile_id", "registration_number")));
    }

    private DriverProfile createDriverProfile() {
        User driver = User.createPublicRegistration(
                "Rajesh Kumar",
                "rajesh@example.com",
                "+919876543210",
                "hashed",
                UserRole.DRIVER
        );
        return new DriverProfile(driver, "KA01-20200012345", LocalDate.now().plusYears(3));
    }
}
